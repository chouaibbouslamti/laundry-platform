import React from 'react';
import { cn } from '@/lib/utils';

export interface InputProps extends React.InputHTMLAttributes<HTMLInputElement> {
  variant?: 'default' | 'outline';
  inputSize?: 'sm' | 'md' | 'lg';
}

const sizes: Record<'sm' | 'md' | 'lg', string> = {
  sm: 'h-8 px-2.5 text-sm',
  md: 'h-10 px-3 text-sm',
  lg: 'h-12 px-4 text-base',
};

export const Input = React.forwardRef<HTMLInputElement, InputProps>(
  ({ type = 'text', variant = 'default', inputSize = 'md', className, ...rest }, ref) => {
    return (
      <input
        ref={ref}
        type={type}
        className={cn(
          'w-full rounded-md border border-border text-deep-ink placeholder:text-deep-ink/40 transition-colors focus:border-transparent focus:outline-none focus:ring-2 focus:ring-cinematic-amber disabled:pointer-events-none disabled:opacity-50',
          variant === 'outline' ? 'bg-transparent' : 'bg-soft-paper',
          sizes[inputSize],
          className
        )}
        {...rest}
      />
    );
  }
);

Input.displayName = 'Input';
