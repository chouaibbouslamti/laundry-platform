import React from 'react';
import { cn } from '@/lib/utils';

interface AvatarProps extends React.ImgHTMLAttributes<HTMLImageElement> {
  className?: string;
  size?: 'sm' | 'md' | 'lg';
}

export const Avatar = React.forwardRef<HTMLImageElement, AvatarProps>(
  ({ src, srcSet, sizes, className, size = 'md', alt = '', ...rest }, ref) => {
    const sizesMap = {
      sm: 'h-8 w-8',
      md: 'h-10 w-10',
      lg: 'h-14 w-14',
    };

    return (
      <img
        ref={ref}
        src={src}
        srcSet={srcSet}
        sizes={sizes}
        alt={alt}
        className={cn('flex shrink-0 overflow-hidden rounded-full object-cover', sizesMap[size], className)}
        {...rest}
      />
    );
  }
);

Avatar.displayName = 'Avatar';
