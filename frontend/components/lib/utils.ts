import clsx from 'clsx';

export function cn(...classes: string[]) {
  return clsx(...classes);
}

export function computeAspectRatio(className: string): number {
  const match = className.match(/aspect-(\d+)-(\d+)/);
  if (!match) return null;
  return parseInt(match[1]) / parseInt(match[2]);
}