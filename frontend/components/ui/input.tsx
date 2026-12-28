import { cn } from '@/lib/utils';

interface InputProps extends React.InputHTMLAttributes<HTMLInputElement> {
  type?: 'text' | 'email' | 'password' | 'number';
  variant?: 'default' | 'outline';
  size?: 'sm' | 'md' | 'lg';
}

export const Input = React.forwardRef<HTMLInputElement, InputProps>((props, ref) => {
  const { type = 'text', variant = 'default', size = 'md', className, ...rest } = props;
  const sizes = {
    sm: 'h-8 rounded-md border border-border p-2 text-sm',
    md: 'h-10 rounded-md border border-border p-3 text-base',
    lg: 'h-12 rounded-md border border-border p-4 text-base',
  };
  const baseClasses = 'transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-cinematic-amber disabled:opacity-50 disabled:pointer-events-none';

  return (
    <input
      type={type}
      className={cn(
        'appearance-none w-full',
        baseClasses,
        variant === 'outline' && 'border-2 border-border text-deep-ink placeholder:text-muted-foreground',
        variant === 'default' && 'bg-soft-paper text-deep-ink placeholder:text-muted-foreground',
        sizes[size],
        className
      )}
      ref={ref}
      {...rest}
    />
  );
});

Input.displayName = 'Input';