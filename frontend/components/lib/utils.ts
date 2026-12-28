import clsx, { type ClassValue } from 'clsx';

export function cn(...classes: ClassValue[]) {
  return clsx(...classes);
}

export function computeAspectRatio(className: string): number | null {
  const match = className.match(/aspect-(\d+)-(\d+)/);
  if (!match) return null;
  return parseInt(match[1], 10) / parseInt(match[2], 10);
}
