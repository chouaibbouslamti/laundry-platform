import { cn } from '@/lib/utils';

interface CardProps {
  className?: string;
  classNameHeader?: string;
}

export const Card = React.forwardRef<
  HTMLDivElement,
  React.HTMLProps<HTMLDivElement>
>((props, ref) => {
  return (
    <div
      ref={ref}
      className={cn(
        'rounded-lg border bg-white overflow-hidden',
        props.className
      )}
      {...props}
    />
  );
});

Card.displayName = 'Card';

export const CardHeader = React.forwardRef<
  HTMLDivElement,
  React.HTMLDivElementProps
>((props, ref) => {
  return (
    <div
      ref={ref}
      className={cn(
        'p-4',
        'border-b border-border',
        props.classNameHeader
      )}
      {...props}
    />
  );
});

CardHeader.displayName = 'CardHeader';

export const CardContent = React.forwardRef<
  HTMLDivElement,
  React.HTMLDivElementProps
>((props, ref) => {
  return (
    <div
      ref={ref}
      className={cn(
        'p-4',
        'prose-prose--lg prose',
        props.className
      )}
      {...props}
    />
  );
});

CardContent.displayName = 'CardContent';