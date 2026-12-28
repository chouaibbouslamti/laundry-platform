import React from 'react';

interface AvatarProps extends React.ImgHTMLAttributes<HTMLImageElement> {
  className?: string;
  size?: 'sm' | 'md' | 'lg';
}

export const Avatar = React.forwardRef<
  HTMLImageElement,
  AvatarProps
>((props, ref) => {
  const { src, srcSet, sizes, className, size = 'md', ...rest } = props;
  const sizesMap = {
    sm: 'w-8 h-8',
    md: 'w-10 h-10',
    lg: 'w-14 h-14',
  };

  return (
    <img
      ref={ref}
      src={src}
      srcSet={srcSet}
      sizes={sizes}
      className={cn(
        'rounded-full overflow-hidden',
        'flex shrink-0',
        sizesMap[size],
        className
      )}
      {...rest}
    />
  );
});

Avatar.displayName = 'Avatar';