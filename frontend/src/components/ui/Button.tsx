import type { ButtonHTMLAttributes, ReactNode } from 'react';
import { Spinner } from './Spinner';

export type ButtonVariant = 'primary' | 'secondary' | 'ghost' | 'danger';
export type ButtonSize = 'sm' | 'md';

const baseClasses =
  'inline-flex items-center justify-center gap-2 rounded-full font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 disabled:cursor-not-allowed';

const variantClasses: Record<ButtonVariant, string> = {
  primary:
    'bg-gradient-to-br from-teal-800 to-emerald-600 text-white shadow-md shadow-teal-900/15 hover:from-teal-900 hover:to-emerald-700 disabled:from-teal-300 disabled:to-teal-300 disabled:shadow-none',
  secondary:
    'bg-white/90 text-stone-800 shadow-sm ring-1 ring-inset ring-stone-300 hover:bg-white disabled:bg-stone-50 disabled:text-stone-400 disabled:shadow-none disabled:ring-stone-200',
  ghost: 'text-stone-600 hover:bg-white/70 hover:text-stone-900 disabled:text-stone-400 disabled:hover:bg-transparent',
  danger: 'bg-rose-600 text-white shadow-sm hover:bg-rose-700 disabled:bg-rose-300 disabled:shadow-none',
};

const sizeClasses: Record<ButtonSize, string> = {
  sm: 'h-8 px-3 text-sm',
  md: 'h-11 px-5 text-sm',
};

/**
 * Classes for a button-shaped control. Use it on a router link so links and buttons look the same.
 */
export function buttonClassName({ variant = 'primary', size = 'md' }: { variant?: ButtonVariant; size?: ButtonSize } = {}): string {
  return [baseClasses, variantClasses[variant], sizeClasses[size]].join(' ');
}

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
  size?: ButtonSize;
  loading?: boolean;
  children: ReactNode;
}

/** Primary action control. Shows a spinner and disables itself while `loading`. */
export function Button({
  variant = 'primary',
  size = 'md',
  loading = false,
  disabled,
  className = '',
  children,
  type = 'button',
  ...rest
}: ButtonProps) {
  return (
    <button
      type={type}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      className={[buttonClassName({ variant, size }), className].join(' ')}
      {...rest}
    >
      {loading && <Spinner className="size-4" />}
      {children}
    </button>
  );
}
