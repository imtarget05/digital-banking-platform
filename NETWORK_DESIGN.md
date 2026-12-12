# Network design

Status: target architecture. No VNet, private cluster, tunnel or DNS has been configured.

## LAB

Compose network with database reachable only by app containers and loopback developer tooling. AKS labs are time-boxed and torn down. Avoid paid NAT and private endpoints until the networking exercise requires them.

## PRODUCTION_REFERENCE

```mermaid
flowchart TB
 CF[Cloudflare WAF] --> Tunnel[Outbound Tunnel]
 Access[Zero Trust Access] --> Tunnel
 Tunnel --> AppSubnet[Ingress subnet]
 AppSubnet --> AKS[Private AKS]
 AKS --> DataSubnet[Private service subnet]
 DataSubnet --> PG[(PostgreSQL Private Link)]
 DataSubnet --> KV[Key Vault Private Link]
 DataSubnet --> EH[Event Hubs Private Link]
 DNS[Private DNS zones] -. resolves .-> DataSubnet
 NSG[NSGs] -. restricts .-> AppSubnet
 Egress[Controlled egress / NAT if needed] --> Internet
```

Use distinct subnets for AKS nodes, ingress and private endpoints as required by Azure service constraints. Define outbound path, DNS forwarding and firewall policy explicitly. Do not expose PostgreSQL, AKS API or admin interfaces publicly.
