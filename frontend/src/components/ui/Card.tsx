import type { ReactNode } from 'react';

/** Surface container used for every grouped block of content: white, hairline border, very light shadow. */
export function Card({
  children,
  className = '',
  as: Tag = 'section',
}: {
  children: ReactNode;
  className?: string;
  as?: 'section' | 'article' | 'div';
}) {
  return (
    <Tag
      className={`rounded-2xl border border-white/80 bg-white/85 p-5 shadow-[0_16px_40px_-28px_rgba(28,25,23,0.55)] backdrop-blur-sm sm:p-6 ${className}`}
    >
      {children}
    </Tag>
  );
}
