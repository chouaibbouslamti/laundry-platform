import type { Metadata } from 'next';
import LoginForm from '@/components/auth/LoginForm';

export const metadata: Metadata = {
  title: 'Sign in · iclean',
  description: 'Sign in to your iclean account.',
};

export default function LoginPage() {
  return <LoginForm />;
}
