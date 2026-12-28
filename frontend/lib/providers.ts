export interface ProviderService {
  name: string;
  price: string;
  description: string;
}

export interface Provider {
  id: string;
  name: string;
  tagline: string;
  location: string;
  rating: number;
  verified: boolean;
  bio: string;
  priceFrom: string;
  services: ProviderService[];
  image: string;
}

export const providers: Provider[] = [
  {
    id: '1',
    name: 'Laundry Elite',
    tagline: 'Premium garment care since 2010',
    location: 'Portland, OR',
    rating: 4.9,
    verified: true,
    bio: 'Specializing in premium fabric care with over fifteen years of experience. Our team treats every garment with the utmost care and attention to detail, from everyday cotton to structured tailoring.',
    priceFrom: '$1.29/kg',
    services: [
      { name: 'Wash & Fold', price: '$1.29/kg', description: 'Cleaned, dried, and folded by weight' },
      { name: 'Dry Clean', price: '$1.79/kg', description: 'Specialized dry cleaning for delicate fabrics' },
      { name: 'Ironing Only', price: '$0.89/item', description: 'Professional pressing and finishing' },
    ],
    image: '/placeholder-provider-1.svg',
  },
  {
    id: '2',
    name: 'Silk & Sable',
    tagline: 'Delicate fabrics, handled with intent',
    location: 'Seattle, WA',
    rating: 4.8,
    verified: true,
    bio: 'A boutique atelier focused on silk, wool, cashmere and other delicate fibres. Each piece is inspected, hand-finished, and photographed before and after care.',
    priceFrom: '$1.79/kg',
    services: [
      { name: 'Dry Clean', price: '$1.79/kg', description: 'Gentle solvent care for delicate fabrics' },
      { name: 'Delicate', price: '$2.40/kg', description: 'Hand-finished treatment for fine fibres' },
      { name: 'Hand Wash', price: '$3.10/item', description: 'Cold hand wash and flat dry' },
    ],
    image: '/placeholder-provider-2.svg',
  },
  {
    id: '3',
    name: 'Coastal Care',
    tagline: 'Pickup to return, without the friction',
    location: 'San Diego, CA',
    rating: 4.9,
    verified: true,
    bio: 'Neighbourhood laundry built around a simple promise: clean clothes, clear custody, and delivery that fits your day. Eco-conscious detergents and efficient equipment as standard.',
    priceFrom: '$1.19/kg',
    services: [
      { name: 'Wash & Fold', price: '$1.19/kg', description: 'Cleaned, dried, and folded by weight' },
      { name: 'Delicate', price: '$1.95/kg', description: 'Gentle cycle for sensitive fabrics' },
      { name: 'Pickup & Delivery', price: 'Included', description: 'Scheduled collection and return' },
    ],
    image: '/placeholder-provider-3.svg',
  },
];

export function getProvider(id: string): Provider | undefined {
  return providers.find((provider) => provider.id === id);
}
