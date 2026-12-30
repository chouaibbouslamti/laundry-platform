'use client';

import { useCallback, useEffect, useRef, useState, type DragEvent, type FormEvent } from 'react';
import {
  ApiError,
  providerApi,
  type PostImage,
  type PostServiceInput,
  type PostUnit,
  type PostWritePayload,
  type ProviderOwnProfile,
  type ProviderPost,
} from '@/lib/api';
import {
  defaultPostLocation,
  MAX_POST_PHOTOS,
  POST_SERVICE_OPTIONS,
  postImageUrl,
} from '@/lib/posts';

interface PostComposerModalProps {
  open: boolean;
  token: string;
  profile: ProviderOwnProfile | null;
  editing: ProviderPost | null;
  onClose: () => void;
  onSaved: (post: ProviderPost, wasEdit: boolean) => void;
}

interface DraftService {
  key: string;
  kind: string;
  customLabel: string;
  price: string;
  unit: PostUnit;
}

interface NewPhoto {
  key: string;
  file: File;
  previewUrl: string;
}

const PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
const MAX_SOURCE_BYTES = 15 * 1024 * 1024;
const MAX_STORED_BYTES = 3 * 1024 * 1024;
const MAX_IMAGE_DIMENSION = 1280;

function newServiceRow(): DraftService {
  return {
    key: `svc-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
    kind: 'WASH_AND_FOLD',
    customLabel: '',
    price: '',
    unit: 'PIECE',
  };
}

function loadImageElement(file: File): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file);
    const image = new Image();
    image.onload = () => {
      URL.revokeObjectURL(url);
      resolve(image);
    };
    image.onerror = () => {
      URL.revokeObjectURL(url);
      reject(new Error('Could not read this image'));
    };
    image.src = url;
  });
}

function canvasToJpeg(canvas: HTMLCanvasElement, quality: number): Promise<Blob | null> {
  return new Promise((resolve) => {
    canvas.toBlob((blob) => resolve(blob), 'image/jpeg', quality);
  });
}

/** Validates, resizes to at most 1280px and re-encodes a photo as a compact JPEG. */
async function preparePhoto(file: File): Promise<File> {
  if (!PHOTO_TYPES.includes(file.type)) {
    throw new Error(`${file.name} is not a JPEG, PNG or WebP image.`);
  }
  if (file.size > MAX_SOURCE_BYTES) {
    throw new Error(`${file.name} is too large (max 15 MB).`);
  }
  try {
    const image = await loadImageElement(file);
    const width = image.naturalWidth || image.width;
    const height = image.naturalHeight || image.height;
    if (!width || !height) {
      throw new Error('Invalid image dimensions');
    }
    const scale = Math.min(1, MAX_IMAGE_DIMENSION / Math.max(width, height));
    const targetWidth = Math.max(1, Math.round(width * scale));
    const targetHeight = Math.max(1, Math.round(height * scale));
    const canvas = document.createElement('canvas');
    canvas.width = targetWidth;
    canvas.height = targetHeight;
    const context = canvas.getContext('2d');
    if (!context) {
      throw new Error('Canvas unavailable');
    }
    context.fillStyle = '#ffffff';
    context.fillRect(0, 0, targetWidth, targetHeight);
    context.drawImage(image, 0, 0, targetWidth, targetHeight);

    let blob = await canvasToJpeg(canvas, 0.82);
    if (blob && blob.size > MAX_STORED_BYTES) {
      blob = await canvasToJpeg(canvas, 0.66);
    }
    if (!blob || blob.size > MAX_STORED_BYTES) {
      throw new Error('Compressed photo is still too large');
    }
    const baseName = file.name.replace(/\.[^.]+$/, '').trim() || 'photo';
    return new File([blob], `${baseName}.jpg`, {
      type: 'image/jpeg',
      lastModified: Date.now(),
    });
  } catch (error) {
    // Fall back to the original upload when the browser cannot decode/re-encode it.
    if (file.size <= MAX_STORED_BYTES) {
      return file;
    }
    throw error instanceof Error ? error : new Error(`${file.name} could not be processed`);
  }
}

const FIELD_CLASS =
  'w-full rounded-xl border border-white/10 bg-white/[0.04] px-3.5 py-2.5 text-sm text-white placeholder:text-slate-500 transition focus:border-sky-400/60 focus:outline-none focus:ring-2 focus:ring-sky-400/20';
const LABEL_CLASS = 'mb-1.5 block text-xs font-medium text-slate-300';

export default function PostComposerModal({
  open,
  token,
  profile,
  editing,
  onClose,
  onSaved,
}: PostComposerModalProps) {
  const [title, setTitle] = useState('');
  const [bio, setBio] = useState('');
  const [location, setLocation] = useState('');
  const [pickup, setPickup] = useState<'yes' | 'no'>('no');
  const [services, setServices] = useState<DraftService[]>([newServiceRow()]);
  const [keptImages, setKeptImages] = useState<PostImage[]>([]);
  const [newPhotos, setNewPhotos] = useState<NewPhoto[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [processingPhotos, setProcessingPhotos] = useState(false);
  const [dragging, setDragging] = useState(false);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const photosRef = useRef<NewPhoto[]>([]);
  photosRef.current = newPhotos;

  // Revoke any preview URLs still alive when the component unmounts.
  useEffect(() => {
    return () => {
      photosRef.current.forEach((photo) => URL.revokeObjectURL(photo.previewUrl));
    };
  }, []);

  // Reset the form whenever the modal is opened (for a new or existing post).
  useEffect(() => {
    if (!open) {
      return;
    }
    setTitle(editing?.title ?? '');
    setBio(editing?.bio ?? '');
    setLocation(editing ? editing.locationLabel : defaultPostLocation(profile));
    setServices(
      editing && editing.services.length > 0
        ? editing.services.map((service, index) => ({
            key: `edit-${index}-${Date.now()}`,
            kind: service.serviceCode ?? 'OTHER',
            customLabel: service.serviceCode ? '' : service.label,
            price: String(service.price),
            unit: service.unit,
          }))
        : [newServiceRow()],
    );
    setKeptImages(editing?.images ?? []);
    setNewPhotos((previous) => {
      previous.forEach((photo) => URL.revokeObjectURL(photo.previewUrl));
      return [];
    });
    setPickup(editing?.pickup === true ? 'yes' : 'no');
    setError(null);
    setSubmitting(false);
    setProcessingPhotos(false);
    setDragging(false);
  }, [open, editing, profile]);

  // Lock background scroll while open and close on Escape.
  useEffect(() => {
    if (!open) {
      return;
    }
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const handleKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !submitting) {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKey);
    return () => {
      document.body.style.overflow = previousOverflow;
      window.removeEventListener('keydown', handleKey);
    };
  }, [open, onClose, submitting]);

  const addFiles = useCallback(
    async (fileList: File[]) => {
      if (fileList.length === 0 || processingPhotos) {
        return;
      }
      const used = keptImages.length + newPhotos.length;
      const slots = MAX_POST_PHOTOS - used;
      if (slots <= 0) {
        setError('You can add up to 4 photos per post.');
        return;
      }
      const chosen = fileList.slice(0, slots);
      if (fileList.length > slots) {
        setError(`Only ${slots} more photo${slots === 1 ? '' : 's'} can be added (max 4).`);
      } else {
        setError(null);
      }
      setProcessingPhotos(true);
      try {
        const prepared = await Promise.all(chosen.map((file) => preparePhoto(file)));
        setNewPhotos((previous) => {
          const room = Math.max(0, MAX_POST_PHOTOS - keptImages.length - previous.length);
          const next = prepared.slice(0, room).map((file) => ({
            key: `photo-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
            file,
            previewUrl: URL.createObjectURL(file),
          }));
          return [...previous, ...next];
        });
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Could not process the selected photo.');
      } finally {
        setProcessingPhotos(false);
        if (fileInputRef.current) {
          fileInputRef.current.value = '';
        }
      }
    },
    [keptImages.length, newPhotos.length, processingPhotos],
  );

  if (!open) {
    return null;
  }

  const totalImages = keptImages.length + newPhotos.length;
  const isEditing = Boolean(editing);

  function updateService(key: string, patch: Partial<DraftService>) {
    setServices((previous) =>
      previous.map((service) => (service.key === key ? { ...service, ...patch } : service)),
    );
  }

  function removeService(key: string) {
    setServices((previous) => previous.filter((service) => service.key !== key));
  }

  function removeKeptImage(id: string) {
    setKeptImages((previous) => previous.filter((image) => image.id !== id));
  }

  function removeNewPhoto(key: string) {
    setNewPhotos((previous) => {
      const target = previous.find((photo) => photo.key === key);
      if (target) {
        URL.revokeObjectURL(target.previewUrl);
      }
      return previous.filter((photo) => photo.key !== key);
    });
  }

  function handleDrop(event: DragEvent<HTMLDivElement>) {
    event.preventDefault();
    setDragging(false);
    const files = Array.from(event.dataTransfer.files ?? []);
    if (files.length > 0) {
      void addFiles(files);
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    setError(null);

    const cleanTitle = title.trim();
    const cleanBio = bio.trim();
    const cleanLocation = location.trim();
    if (!cleanTitle) {
      setError('Add a title for your announcement.');
      return;
    }
    if (cleanTitle.length > 120) {
      setError('Title must be 120 characters or fewer.');
      return;
    }
    if (!cleanBio) {
      setError('Add a short description of your offer.');
      return;
    }
    if (cleanBio.length > 2000) {
      setError('Description must be 2000 characters or fewer.');
      return;
    }
    if (!cleanLocation) {
      setError('Add a location so clients know where you are.');
      return;
    }
    if (cleanLocation.length > 200) {
      setError('Location must be 200 characters or fewer.');
      return;
    }
    if (services.length === 0) {
      setError('Add at least one service and price.');
      return;
    }
    if (services.length > 10) {
      setError('A post can list up to 10 services.');
      return;
    }

    const payloadServices: PostServiceInput[] = [];
    for (let index = 0; index < services.length; index += 1) {
      const service = services[index];
      const preset = POST_SERVICE_OPTIONS.find((option) => option.code === service.kind);
      const label = service.kind === 'OTHER' ? service.customLabel.trim() : (preset?.label ?? '');
      if (!label) {
        setError(`Service ${index + 1}: enter a service name.`);
        return;
      }
      if (label.length > 80) {
        setError(`Service ${index + 1}: name must be 80 characters or fewer.`);
        return;
      }
      const rawPrice = service.price.trim().replace(',', '.');
      const price = Number(rawPrice);
      if (!rawPrice || !Number.isFinite(price) || price < 0) {
        setError(`Service ${index + 1}: enter a valid price.`);
        return;
      }
      if (price > 100000) {
        setError(`Service ${index + 1}: price is too high.`);
        return;
      }
      payloadServices.push({
        serviceCode: service.kind === 'OTHER' ? null : service.kind,
        label,
        price: Math.round(price * 100) / 100,
        currency: 'MAD',
        unit: service.unit,
      });
    }

    if (totalImages > MAX_POST_PHOTOS) {
      setError('You can add up to 4 photos per post.');
      return;
    }

    const payload: PostWritePayload = {
      title: cleanTitle,
      bio: cleanBio,
      locationLabel: cleanLocation,
      pickup: pickup === 'yes',
      services: payloadServices,
      keepImageIds: keptImages.map((image) => image.id),
    };
    const files = newPhotos.map((photo) => photo.file);

    setSubmitting(true);
    try {
      const saved = editing
        ? await providerApi.updatePost(token, editing.id, payload, files)
        : await providerApi.createPost(token, payload, files);
      onSaved(saved, isEditing);
      onClose();
    } catch (err) {
      setError(
        err instanceof ApiError ? err.message : 'Could not save your post. Please try again.',
      );
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 overflow-y-auto"
      role="dialog"
      aria-modal="true"
      aria-labelledby="post-composer-title"
    >
      <div
        className="fixed inset-0 bg-[#02080c]/80 backdrop-blur-sm"
        aria-hidden="true"
        onClick={() => {
          if (!submitting) {
            onClose();
          }
        }}
      />

      <div className="relative flex min-h-full items-center justify-center p-4 sm:p-6">
        <div className="relative w-full max-w-2xl rounded-3xl border border-white/10 bg-[#06141d] shadow-2xl shadow-black/60">
          <div className="flex items-start justify-between gap-4 border-b border-white/10 px-5 py-4 sm:px-6">
            <div>
              <p className="text-[11px] font-semibold uppercase tracking-[0.2em] text-sky-300/90">
                {isEditing ? 'Edit announcement' : 'New announcement'}
              </p>
              <h2 id="post-composer-title" className="mt-1 text-xl font-bold text-white">
                {isEditing ? 'Update your post' : 'Share an offer with clients'}
              </h2>
            </div>
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              aria-label="Close"
              className="rounded-xl border border-white/10 bg-white/5 p-2 text-slate-300 transition hover:bg-white/10 hover:text-white disabled:opacity-50"
            >
              <svg viewBox="0 0 20 20" fill="none" className="h-5 w-5" aria-hidden="true">
                <path
                  d="M5 5l10 10M15 5L5 15"
                  stroke="currentColor"
                  strokeWidth="1.7"
                  strokeLinecap="round"
                />
              </svg>
            </button>
          </div>

          <form onSubmit={handleSubmit} noValidate className="space-y-5 px-5 py-5 sm:px-6">
            {error && (
              <div
                role="alert"
                className="rounded-xl border border-rose-400/30 bg-rose-500/10 px-4 py-3 text-sm text-rose-200"
              >
                {error}
              </div>
            )}

            <div>
              <label htmlFor="post-title" className={LABEL_CLASS}>
                Title
              </label>
              <input
                id="post-title"
                type="text"
                value={title}
                onChange={(event) => setTitle(event.target.value)}
                maxLength={120}
                placeholder="e.g. Weekend express: wash & iron ready in 24h"
                className={FIELD_CLASS}
                required
              />
              <p className="mt-1 text-right text-[11px] text-slate-500">{title.length}/120</p>
            </div>

            <div>
              <label htmlFor="post-bio" className={LABEL_CLASS}>
                Description
              </label>
              <textarea
                id="post-bio"
                value={bio}
                onChange={(event) => setBio(event.target.value)}
                rows={4}
                maxLength={2000}
                placeholder="Tell clients what makes your service special, turnaround times, pickup options..."
                className={`${FIELD_CLASS} resize-y`}
                required
              />
              <p className="mt-1 text-right text-[11px] text-slate-500">{bio.length}/2000</p>
            </div>

            <div>
              <label htmlFor="post-location" className={LABEL_CLASS}>
                Location
              </label>
              <input
                id="post-location"
                type="text"
                value={location}
                onChange={(event) => setLocation(event.target.value)}
                maxLength={200}
                placeholder="Street, district, city"
                className={FIELD_CLASS}
                required
              />
            </div>

            <div>
              <label className={LABEL_CLASS}>Pickup service</label>
              <div className="flex gap-3">
                <label className="flex items-center gap-2 cursor-pointer">
                  <input
                    type="radio"
                    name="pickup"
                    value="yes"
                    checked={pickup === 'yes'}
                    onChange={() => setPickup('yes')}
                    className="h-4 w-4 appearance-none rounded-full border-2 border-white/20 bg-transparent checked:border-sky-400 checked:bg-sky-400 checked:after:hidden focus:outline-none focus:ring-2 focus:ring-sky-400/20 transition"
                  />
                  <span className="text-sm text-white">Yes, I offer pickup</span>
                </label>
                <label className="flex items-center gap-2 cursor-pointer">
                  <input
                    type="radio"
                    name="pickup"
                    value="no"
                    checked={pickup === 'no'}
                    onChange={() => setPickup('no')}
                    className="h-4 w-4 appearance-none rounded-full border-2 border-white/20 bg-transparent checked:border-sky-400 checked:bg-sky-400 checked:after:hidden focus:outline-none focus:ring-2 focus:ring-sky-400/20 transition"
                  />
                  <span className="text-sm text-white">No pickup (drop-off only)</span>
                </label>
              </div>
            </div>

            <div>
              <div className="mb-2 flex items-center justify-between gap-3">
                <span className={LABEL_CLASS}>Services &amp; prices</span>
                <button
                  type="button"
                  onClick={() => {
                    if (services.length < 10) {
                      setServices((previous) => [...previous, newServiceRow()]);
                    }
                  }}
                  disabled={services.length >= 10}
                  className="rounded-lg border border-sky-400/30 bg-sky-400/10 px-2.5 py-1 text-xs font-semibold text-sky-200 transition hover:bg-sky-400/20 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  + Add service
                </button>
              </div>
              <div className="space-y-2.5">
                {services.map((service, index) => (
                  <div
                    key={service.key}
                    className="rounded-2xl border border-white/10 bg-white/[0.02] p-3"
                  >
                    <div className="grid gap-2 sm:grid-cols-[1.4fr_0.8fr_0.75fr_auto]">
                      <select
                        aria-label={`Service ${index + 1} type`}
                        value={service.kind}
                        onChange={(event) => updateService(service.key, { kind: event.target.value })}
                        className={FIELD_CLASS}
                      >
                        {POST_SERVICE_OPTIONS.map((option) => (
                          <option key={option.code} value={option.code} className="bg-[#06141d]">
                            {option.label}
                          </option>
                        ))}
                        <option value="OTHER" className="bg-[#06141d]">
                          Other service
                        </option>
                      </select>
                      <input
                        aria-label={`Service ${index + 1} price in MAD`}
                        type="number"
                        inputMode="decimal"
                        min="0"
                        max="100000"
                        step="0.01"
                        value={service.price}
                        onChange={(event) =>
                          updateService(service.key, { price: event.target.value })
                        }
                        placeholder="Price (MAD)"
                        className={FIELD_CLASS}
                      />
                      <select
                        aria-label={`Service ${index + 1} unit`}
                        value={service.unit}
                        onChange={(event) =>
                          updateService(service.key, { unit: event.target.value as PostUnit })
                        }
                        className={FIELD_CLASS}
                      >
                        <option value="PIECE" className="bg-[#06141d]">
                          per piece
                        </option>
                        <option value="KG" className="bg-[#06141d]">
                          per kg
                        </option>
                      </select>
                      <button
                        type="button"
                        onClick={() => removeService(service.key)}
                        disabled={services.length === 1}
                        aria-label={`Remove service ${index + 1}`}
                        className="flex items-center justify-center rounded-xl border border-white/10 bg-white/[0.03] px-3 py-2 text-slate-400 transition hover:border-rose-400/40 hover:bg-rose-500/10 hover:text-rose-200 disabled:cursor-not-allowed disabled:opacity-30"
                      >
                        <svg viewBox="0 0 20 20" fill="none" className="h-4 w-4" aria-hidden="true">
                          <path
                            d="M4 6h12M8 6V4.5h4V6m-6 0l.6 9.5h6.8L14 6M8.5 9v4m3-4v4"
                            stroke="currentColor"
                            strokeWidth="1.5"
                            strokeLinecap="round"
                            strokeLinejoin="round"
                          />
                        </svg>
                      </button>
                    </div>
                    {service.kind === 'OTHER' && (
                      <input
                        type="text"
                        value={service.customLabel}
                        onChange={(event) =>
                          updateService(service.key, { customLabel: event.target.value })
                        }
                        maxLength={80}
                        placeholder="Service name (e.g. Duvet cleaning)"
                        aria-label={`Service ${index + 1} name`}
                        className={`${FIELD_CLASS} mt-2`}
                      />
                    )}
                  </div>
                ))}
              </div>
            </div>

            <div>
              <div className="mb-2 flex items-center justify-between gap-3">
                <span className={LABEL_CLASS}>
                  Photos <span className="font-normal text-slate-500">(optional)</span>
                </span>
                <span className="text-[11px] text-slate-500">{totalImages}/4</span>
              </div>

              {totalImages > 0 && (
                <div className="mb-3 grid grid-cols-2 gap-2 sm:grid-cols-4">
                  {keptImages.map((image) => (
                    <div
                      key={image.id}
                      className="group relative aspect-square overflow-hidden rounded-xl border border-white/10 bg-black/30"
                    >
                      {/* eslint-disable-next-line @next/next/no-img-element */}
                      <img
                        src={postImageUrl(image.url)}
                        alt="Post photo"
                        className="h-full w-full object-cover"
                      />
                      <button
                        type="button"
                        onClick={() => removeKeptImage(image.id)}
                        aria-label="Remove photo"
                        className="absolute right-1.5 top-1.5 rounded-full bg-black/70 p-1.5 text-white transition hover:bg-rose-500"
                      >
                        <svg viewBox="0 0 20 20" fill="none" className="h-3.5 w-3.5" aria-hidden="true">
                          <path
                            d="M5 5l10 10M15 5L5 15"
                            stroke="currentColor"
                            strokeWidth="2"
                            strokeLinecap="round"
                          />
                        </svg>
                      </button>
                    </div>
                  ))}
                  {newPhotos.map((photo) => (
                    <div
                      key={photo.key}
                      className="group relative aspect-square overflow-hidden rounded-xl border border-sky-400/30 bg-black/30"
                    >
                      {/* eslint-disable-next-line @next/next/no-img-element */}
                      <img
                        src={photo.previewUrl}
                        alt={photo.file.name}
                        className="h-full w-full object-cover"
                      />
                      <span className="absolute bottom-1 left-1 rounded bg-black/70 px-1.5 py-0.5 text-[10px] font-medium text-sky-200">
                        New
                      </span>
                      <button
                        type="button"
                        onClick={() => removeNewPhoto(photo.key)}
                        aria-label="Remove photo"
                        className="absolute right-1.5 top-1.5 rounded-full bg-black/70 p-1.5 text-white transition hover:bg-rose-500"
                      >
                        <svg viewBox="0 0 20 20" fill="none" className="h-3.5 w-3.5" aria-hidden="true">
                          <path
                            d="M5 5l10 10M15 5L5 15"
                            stroke="currentColor"
                            strokeWidth="2"
                            strokeLinecap="round"
                          />
                        </svg>
                      </button>
                    </div>
                  ))}
                </div>
              )}

              {totalImages < MAX_POST_PHOTOS && (
                <div
                  onDragOver={(event) => {
                    event.preventDefault();
                    setDragging(true);
                  }}
                  onDragLeave={() => setDragging(false)}
                  onDrop={handleDrop}
                  className={`rounded-2xl border border-dashed px-4 py-5 text-center transition ${
                    dragging
                      ? 'border-sky-400/70 bg-sky-400/10'
                      : 'border-white/15 bg-white/[0.02] hover:border-sky-400/40'
                  }`}
                >
                  <input
                    ref={fileInputRef}
                    id="post-photos"
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    multiple
                    className="sr-only"
                    disabled={processingPhotos || submitting}
                    onChange={(event) => {
                      const files = Array.from(event.target.files ?? []);
                      void addFiles(files);
                    }}
                  />
                  <label
                    htmlFor="post-photos"
                    className={`inline-flex cursor-pointer items-center gap-2 rounded-xl border border-white/10 bg-white/5 px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-white/10 ${
                      processingPhotos || submitting ? 'pointer-events-none opacity-50' : ''
                    }`}
                  >
                    <svg viewBox="0 0 20 20" fill="none" className="h-4 w-4" aria-hidden="true">
                      <path
                        d="M3.5 15.5l4.2-4.4 2.9 2.7 2.2-2.1 3.7 3.8M4 4.5h12a1 1 0 011 1v9a1 1 0 01-1 1H4a1 1 0 01-1-1v-9a1 1 0 011-1zm8.5 2.2h.01"
                        stroke="currentColor"
                        strokeWidth="1.5"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                      />
                    </svg>
                    {processingPhotos ? 'Preparing photos…' : 'Add photos'}
                  </label>
                  <p className="mt-2 text-[11px] text-slate-500">
                    Up to 4 photos · JPEG, PNG or WebP · resized automatically for fast loading
                  </p>
                </div>
              )}
            </div>

            <div className="flex flex-col-reverse gap-2 border-t border-white/10 pt-5 sm:flex-row sm:justify-end">
              <button
                type="button"
                onClick={onClose}
                disabled={submitting}
                className="rounded-xl border border-white/10 bg-white/5 px-4 py-2.5 text-sm font-semibold text-slate-200 transition hover:bg-white/10 disabled:opacity-50"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={submitting || processingPhotos}
                className="rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-5 py-2.5 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500 disabled:cursor-not-allowed disabled:opacity-60"
              >
                {submitting
                  ? isEditing
                    ? 'Saving…'
                    : 'Publishing…'
                  : isEditing
                    ? 'Save changes'
                    : 'Publish post'}
              </button>
            </div>
          </form>
        </div>
      </div>
    </div>
  );
}
