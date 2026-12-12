# Cloudflare architecture

Target design only. Domain, account plan, Zero Trust seats and entitlements are unverified.

```mermaid
flowchart LR
 Customer --> Edge[DNS / WAF]
 Admin --> Access[Zero Trust Access]
 Edge --> Tunnel[Cloudflare Tunnel]
 Access --> Tunnel
 Tunnel --> Ingress[Private AKS ingress]
 Ingress --> API[Bank API]
```

Use WAF for app ingress and Access for operations dashboards. Never publish database or Kubernetes API through Cloudflare. Disable caching for every banking API route. Return `Cache-Control: no-store, private` on sensitive responses and verify cache behavior with staging headers.

References: [Tunnel](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/), [Access applications](https://developers.cloudflare.com/cloudflare-one/applications/configure-apps/), [Cache rules](https://developers.cloudflare.com/cache/how-to/cache-rules/), [WAF](https://developers.cloudflare.com/waf/).
