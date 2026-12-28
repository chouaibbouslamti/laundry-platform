# Static PWA runtime image. Build from ./out (run `npm ci && npm run build`
# first in CI or locally); nginx serves the exported static files.
FROM nginx:1.27-alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY out /usr/share/nginx/html

EXPOSE 80
