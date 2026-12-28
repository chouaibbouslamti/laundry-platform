import { cn } from '@/lib/utils';

interface ButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: 'primary' | 'outline' | 'ghost';
  size?: 'sm' | 'md' | 'lg';
}

export const Button = React.forwardRef<HTMLButtonElement, ButtonProps>((props, ref) => {
  const { variant = 'primary', size = 'md', className, ...rest } = props;
  const variants = {
    primary: 'bg-burnt-copper text-white hover:bg-cinematic-amber',
    outline: 'border-2 border-burnt-copper text-burnt-copper hover:bg-white hover:text-deep-ink',
    ghost: 'hover:bg-water-mist hover:text-deep-ink',
  };
  const sizes = {
    sm: 'h-8 px-3 text-sm',
    md: 'h-10 px-4 text-base',
    lg: 'h-12 px-6 text-lg',
  };

  return (
    <button
      className={cn(
        'inline-flex items-center justify-center rounded-md font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-cinematic-amber disabled:opacity-50 disabled:pointer-events-none',
        variants[variant],
        size && sizes[size],
        className
      )}
      ref={ref}
      {...rest}
    />
  );
});

Button.displayName = 'Button';