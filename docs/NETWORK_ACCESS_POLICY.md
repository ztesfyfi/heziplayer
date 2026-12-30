# Network access policy

HeziPlayer supports both public media services and user-configured LAN services.

## User-configured endpoints

IPTV playlist URLs, Xtream Codes servers, XMLTV EPG URLs, and user-configured web-player pages accept HTTP or HTTPS. They use the `USER_CONFIGURED` address policy so Docker bridge networks, custom private IPv4 subnets, IPv6 ULA, and link-local services can be reached.

The resolver validates the complete DNS answer set and passes those validated addresses to OkHttp. Redirect following is disabled, so a configured endpoint cannot silently redirect the request to a different host.

Private ranges are not hard-coded to one Docker subnet: RFC1918 ranges (10/8, 172.16/12, 192.168/16) are accepted, including common bridge ranges such as 172.17/16 and user-defined 172.x networks. IPv6 ULA (fc00::/7) and link-local ranges are accepted for user-configured endpoints.

Loopback, unspecified, multicast, broadcast, shared-address-space, and reserved/documentation ranges remain blocked. A service inside a Docker container should normally be reached through its published host port or a reachable LAN address, not the Android device's own loopback address.

## HTTP warning

HTTP is unencrypted. Playlist and EPG contents can be observed or modified in transit; Xtream Codes credentials sent over HTTP can also be intercepted. Prefer HTTPS, and use HTTP only for trusted services on a trusted LAN.

## Trust boundary

The private-network exception is used only for user-supplied source endpoints: IPTV/Xtream/EPG URLs, TVBox site APIs from a user-imported site configuration, and web-player pages selected from a configured source. Generic remote metadata/config requests retain the `PUBLIC_ONLY` default. HTTP WebView navigation is restricted to the configured page host; HTTPS navigation remains available. Do not reuse `USER_CONFIGURED` for arbitrary URLs discovered inside untrusted remote content or automatic collection workflows.
