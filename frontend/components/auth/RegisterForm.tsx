'use client';

import dynamic from 'next/dynamic';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useEffect, useState, type FormEvent } from 'react';
import { ApiError } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { ROLES, landingForRoles } from '@/lib/roles';
import type { LatLng } from '@/components/map/LocationPicker';
import AuthShell from './AuthShell';
import { Field, labelClass, PasswordField } from './Field';

// Leaflet touches `window` at import time, so the picker only loads in the browser.
const LocationPicker = dynamic(() => import('@/components/map/LocationPicker'), {
  ssr: false,
  loading: () => (
    <div className="h-64 w-full animate-pulse rounded-2xl border border-white/10 bg-white/[0.03]" />
  ),
});

type RegisterableRole = 'CUSTOMER' | 'PROVIDER';

type FieldName =
  | 'displayName'
  | 'email'
  | 'phone'
  | 'businessName'
  | 'password'
  | 'confirmPassword'
  | 'line1'
  | 'city'
  | 'location';

type FieldErrors = Partial<Record<FieldName, string>>;

function validatePassword(password: string): string | null {
  if (password.length < 8) {
    return 'Password must be at least 8 characters.';
  }
  if (!/[A-Z]/.test(password)) {
    return 'Password must contain at least one uppercase letter.';
  }
  if (!/[a-z]/.test(password)) {
    return 'Password must contain at least one lowercase letter.';
  }
  if (!/[0-9]/.test(password)) {
    return 'Password must contain at least one digit.';
  }
  return null;
}

export default function RegisterForm() {
  const router = useRouter();
  const { register, user, initializing } = useAuth();

  const [role, setRole] = useState<RegisterableRole>('CUSTOMER');
  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [businessName, setBusinessName] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [line1, setLine1] = useState('');
  const [city, setCity] = useState('');
  const [district, setDistrict] = useState('');
  const [postalCode, setPostalCode] = useState('');
  const [location, setLocation] = useState<LatLng | null>(null);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [serverError, setServerError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (!initializing && user) {
      router.replace(landingForRoles(user.roles));
    }
  }, [initializing, user, router]);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) {
      return;
    }

    const nextErrors: FieldErrors = {};
    const trimmedName = displayName.trim();
    const trimmedEmail = email.trim();
    const trimmedPhone = phone.trim();
    const trimmedBusiness = businessName.trim();
    const trimmedLine1 = line1.trim();
    const trimmedCity = city.trim();

    if (!trimmedName) {
      nextErrors.displayName = 'Display name is required.';
    }
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(trimmedEmail)) {
      nextErrors.email = 'Enter a valid email address.';
    }
    if (!trimmedPhone) {
      nextErrors.phone = 'Phone number is required.';
    }
    if (role === 'PROVIDER' && !trimmedBusiness) {
      nextErrors.businessName = 'Business name is required.';
    }
    const passwordError = validatePassword(password);
    if (passwordError) {
      nextErrors.password = passwordError;
    }
    if (confirmPassword !== password) {
      nextErrors.confirmPassword = 'Passwords do not match.';
    }
    if (!trimmedLine1) {
      nextErrors.line1 =
        role === 'PROVIDER' ? 'Business address is required.' : 'Address is required.';
    }
    if (!trimmedCity) {
      nextErrors.city = 'City is required.';
    }
    if (role === 'PROVIDER' && !location) {
      nextErrors.location = 'Pick your business location on the map.';
    }

    setErrors(nextErrors);
    setServerError(null);
    if (Object.keys(nextErrors).length > 0) {
      return;
    }

    setSubmitting(true);
    try {
      const nextUser = await register({
        email: trimmedEmail,
        password,
        phone: trimmedPhone,
        displayName: trimmedName,
        role,
        ...(role === 'PROVIDER' ? { businessName: trimmedBusiness } : {}),
        ...(role === 'PROVIDER' && location
          ? { latitude: location.lat, longitude: location.lng }
          : {}),
        address: {
          label: role === 'PROVIDER' ? 'Business' : 'Home',
          line1: trimmedLine1,
          ...(district.trim() ? { district: district.trim() } : {}),
          city: trimmedCity,
          ...(postalCode.trim() ? { postalCode: postalCode.trim() } : {}),
          countryCode: 'MA',
        },
      });
      router.push(landingForRoles(nextUser.roles));
    } catch (err) {
      setServerError(
        err instanceof ApiError ? err.message : 'Unable to create your account. Please try again.',
      );
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthShell
      title="Create your account"
      subtitle="Join iclean as a client or a laundry provider"
      wide
    >
      <form onSubmit={handleSubmit} noValidate className="space-y-6">
        {serverError && (
          <div
            role="alert"
            className="rounded-xl border border-rose-400/30 bg-rose-500/10 px-4 py-3 text-sm text-rose-200"
          >
            {serverError}
          </div>
        )}

        <fieldset>
          <legend className={labelClass}>Account type</legend>
          <div className="grid gap-2 sm:grid-cols-2">
            {ROLES.map((item) => {
              const enabled = item.selfRegister;
              const selected = role === item.code;
              return (
                <button
                  key={item.code}
                  type="button"
                  disabled={!enabled}
                  aria-pressed={selected}
                  title={
                    enabled ? undefined : 'Admin accounts are provisioned by the platform'
                  }
                  onClick={() => {
                    if (enabled) {
                      setRole(item.code as RegisterableRole);
                    }
                  }}
                  className={`rounded-xl border px-3.5 py-3 text-left transition ${
                    selected
                      ? 'border-sky-400/70 bg-sky-400/10 ring-2 ring-sky-400/20'
                      : enabled
                        ? 'border-white/10 bg-white/[0.03] hover:border-white/25 hover:bg-white/[0.06]'
                        : 'cursor-not-allowed border-white/5 bg-white/[0.02] opacity-55'
                  }`}
                >
                  <span className="flex items-center justify-between gap-2">
                    <span className="text-sm font-semibold text-white">{item.label}</span>
                    {!enabled ? (
                      <span className="rounded-full border border-white/10 px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-slate-400">
                        Provisioned
                      </span>
                    ) : selected ? (
                      <span className="text-xs font-semibold text-sky-300">Selected</span>
                    ) : null}
                  </span>
                  <span className="mt-1 block text-xs leading-relaxed text-slate-400">
                    {item.description}
                  </span>
                </button>
              );
            })}
          </div>
          <p className="mt-2 text-xs text-slate-400">
            Client and Provider accounts can be created here. Admin roles are provisioned by the
            platform.
          </p>
        </fieldset>

        <div className="grid gap-4 sm:grid-cols-2">
          <Field
            label="Display name"
            name="displayName"
            autoComplete="name"
            placeholder="Your full name"
            value={displayName}
            onChange={(event) => setDisplayName(event.target.value)}
            error={errors.displayName}
          />
          <Field
            label="Email"
            type="email"
            name="email"
            autoComplete="email"
            placeholder="you@example.com"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            error={errors.email}
          />
          <Field
            label="Phone"
            type="tel"
            name="phone"
            autoComplete="tel"
            placeholder="+212 6 00 00 00 00"
            value={phone}
            onChange={(event) => setPhone(event.target.value)}
            error={errors.phone}
          />
          {role === 'PROVIDER' && (
            <Field
              label="Business name"
              name="businessName"
              autoComplete="organization"
              placeholder="e.g. Iclean Lavage"
              value={businessName}
              onChange={(event) => setBusinessName(event.target.value)}
              error={errors.businessName}
            />
          )}
        </div>

        <div className="grid gap-4 sm:grid-cols-2">
          <PasswordField
            label="Password"
            name="password"
            autoComplete="new-password"
            placeholder="At least 8 characters"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            error={errors.password}
            hint="8+ characters with uppercase, lowercase and a digit."
          />
          <PasswordField
            label="Confirm password"
            name="confirmPassword"
            autoComplete="new-password"
            placeholder="Repeat your password"
            value={confirmPassword}
            onChange={(event) => setConfirmPassword(event.target.value)}
            error={errors.confirmPassword}
          />
        </div>

        <div>
          <p className={labelClass}>
            {role === 'PROVIDER' ? 'Business address' : 'Home address'}
          </p>
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="sm:col-span-2">
              <Field
                label="Street address"
                name="line1"
                autoComplete="address-line1"
                placeholder="Street, number"
                value={line1}
                onChange={(event) => setLine1(event.target.value)}
                error={errors.line1}
              />
            </div>
            <Field
              label="City"
              name="city"
              autoComplete="address-level2"
              placeholder="Casablanca"
              value={city}
              onChange={(event) => setCity(event.target.value)}
              error={errors.city}
            />
            <Field
              label="District (optional)"
              name="district"
              placeholder="Maarif"
              value={district}
              onChange={(event) => setDistrict(event.target.value)}
            />
            <Field
              label="Postal code (optional)"
              name="postalCode"
              autoComplete="postal-code"
              placeholder="20000"
              value={postalCode}
              onChange={(event) => setPostalCode(event.target.value)}
            />
            <div>
              <span className={labelClass}>Country</span>
              <div className="rounded-xl border border-white/10 bg-white/[0.02] px-4 py-3 text-sm text-slate-300">
                Morocco (MA)
              </div>
            </div>
          </div>
        </div>

        {role === 'PROVIDER' && (
          <div>
            <p className={labelClass}>Business location</p>
            <LocationPicker
              value={location}
              onChange={(next) => {
                setLocation(next);
                if (errors.location) {
                  setErrors((current) => ({ ...current, location: undefined }));
                }
              }}
              error={errors.location}
            />
          </div>
        )}

        <button
          type="submit"
          disabled={submitting}
          className="w-full rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-4 py-3 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500 disabled:cursor-not-allowed disabled:opacity-60"
        >
          {submitting ? 'Creating account…' : 'Create account'}
        </button>
      </form>

      <p className="mt-6 text-center text-sm text-slate-300">
        Already have an account?{' '}
        <Link href="/login/" className="font-semibold text-sky-300 hover:text-sky-200">
          Sign in
        </Link>
      </p>
    </AuthShell>
  );
}
