root /usr/share/nginx/html;
index index.html;
server_tokens off;

add_header Content-Security-Policy "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' https://avatars.githubusercontent.com; object-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'" always;
add_header Referrer-Policy "no-referrer" always;
add_header X-Content-Type-Options "nosniff" always;

proxy_http_version 1.1;
proxy_set_header Host $http_host;
proxy_set_header X-Forwarded-For $remote_addr;
proxy_set_header X-Forwarded-Proto $scheme;
proxy_hide_header Strict-Transport-Security;

limit_req_status 429;
limit_req zone=api burst=60 nodelay;
limit_req zone=login burst=15 nodelay;
limit_req zone=webhook burst=80 nodelay;

location ~ ^/(api|login|github|webhooks)(/|$) {
    proxy_pass http://server:8080;
}

location /assets/ {
    try_files $uri =404;
    expires 1y;
}

location / {
    try_files $uri $uri/ /index.html;
}
