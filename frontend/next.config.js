/** @type {import('next').NextConfig} */
module.exports = {
  reactStrictMode: true,
  images: {
    domains: ['localhost', '127.0.0.1'],
    minimumCacheTTL: 86400,
  },
  // Enable static export for PWA
  output: 'export',
};