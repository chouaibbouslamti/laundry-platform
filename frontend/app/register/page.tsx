import type { Metadata } from 'next';
import RegisterForm from '@/components/auth/RegisterForm';

export const metadata: Metadata = {
  title: 'Create account · iclean',
  description: 'Create a client or provider account on iclean.',
};

export default function RegisterPage() {
  return <RegisterForm />;
}
