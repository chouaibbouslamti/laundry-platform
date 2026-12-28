/** @type {import('tailwindcss').Config} */
module.exports = {
  darkMode: 'class',
  content: [
    './pages/**/*.{js,ts,jsx,tsx}',
    './components/**/*.{js,ts,jsx,tsx}',
    './app/**/*.{js,ts,jsx,tsx}',
  ],
  theme: {
    extend: {
      colors: {
        // Primary palette from visual specification
        deepInk: '#111918',
        midnightTeal: '#172C2B',
        warmIvory: '#F3F0E7',
        softPaper: '#E8E3D8',
        burntCopper: '#BA5938',
        cinematicAmber: '#E5B52F',
        mistSage: '#A8B8AF',
        waterMist: '#D5E3DF',
        
        // Extended palette for interactions
        amberLight: '#FFEAA7',
        sageLight: '#D1E7DD',
        charcoalLight: '#2A2D2E',
        
        // State colors
        success: '#10B981',
        warning: '#F59E0B',
        error: '#EF4444',
        info: '#3B82F6',
      },
      fontFamily: {
        // Expressive heading font
        display: ['"Playfair Display"', 'serif'],
        // Elegant body font
        body: ['"Inter"', 'system-ui', 'sans-serif'],
      },
      borderRadius: {
        lg: 'var(--radius-lg, 0.5rem)',
        md: 'var(--radius-md, 0.375rem)',
        sm: 'var(--radius-sm, 0.25rem)',
        lg-rounded: 'calc(var(--radius-lg) + 4px)',
      },
      boxShadow: {
        ambient: '0 1px 3px 0 rgba(0, 0, 0, 0.1), 0 1px 2px 0 rgba(0, 0, 0, 0.06)',
        rich: '0 4px 6px -1px rgba(0, 0, 0, 0.1), 0 2px 4px -1px rgba(0, 0, 0, 0.05)',
        subtle: '0 1px 2px 0 rgba(0, 0, 0, 0.05)',
      },
    },
  },
  plugins: [
    require('@tailwindcss/typography'),
    require('@tailwindcss/forms'),
    require('@tailwindcss/line-clamp'),
  ],
}