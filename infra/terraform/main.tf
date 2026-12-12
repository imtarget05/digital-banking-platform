locals {
  enabled = var.enable_cloud_resources
  suffix  = "${substr(lower(replace(var.project_name, "-", "")), 0, 12)}${var.resource_suffix}"
  tags    = merge(var.tags, { profile = var.profile })
}

resource "azurerm_resource_group" "project" {
  count    = local.enabled ? 1 : 0
  name     = "${var.project_name}-rg"
  location = var.location
  tags     = local.tags
}

module "network" {
  source              = "./modules/network"
  count               = local.enabled ? 1 : 0
  name                = var.project_name
  location            = var.location
  resource_group_name = azurerm_resource_group.project[0].name
  address_space       = "10.42.0.0/16"
  aks_prefix          = "10.42.0.0/22"
  postgres_prefix     = "10.42.4.0/24"
  tags                = local.tags
}

resource "azurerm_container_registry" "images" {
  count                         = local.enabled ? 1 : 0
  name                          = "${local.suffix}acr"
  resource_group_name           = azurerm_resource_group.project[0].name
  location                      = var.location
  sku                           = var.profile == "lab" ? "Basic" : "Premium"
  admin_enabled                 = false
  public_network_access_enabled = var.profile == "lab"
  tags                          = local.tags
}

resource "azurerm_log_analytics_workspace" "logs" {
  count               = local.enabled ? 1 : 0
  name                = "${var.project_name}-logs"
  location            = var.location
  resource_group_name = azurerm_resource_group.project[0].name
  sku                 = "PerGB2018"
  retention_in_days   = 30
  tags                = local.tags
}

resource "azurerm_user_assigned_identity" "aks" {
  count               = local.enabled ? 1 : 0
  name                = "${var.project_name}-aks-identity"
  location            = var.location
  resource_group_name = azurerm_resource_group.project[0].name
  tags                = local.tags
}

resource "azurerm_role_assignment" "aks_acr_pull" {
  count                = local.enabled ? 1 : 0
  scope                = azurerm_container_registry.images[0].id
  role_definition_name = "AcrPull"
  principal_id         = azurerm_user_assigned_identity.aks[0].principal_id
  principal_type       = "ServicePrincipal"
}

resource "azurerm_private_dns_zone" "acr" {
  count               = local.enabled && var.profile == "production_reference" ? 1 : 0
  name                = "privatelink.azurecr.io"
  resource_group_name = azurerm_resource_group.project[0].name
  tags                = local.tags
}

resource "azurerm_private_dns_zone_virtual_network_link" "acr" {
  count                 = local.enabled && var.profile == "production_reference" ? 1 : 0
  name                  = "${var.project_name}-acr-link"
  private_dns_zone_name = azurerm_private_dns_zone.acr[0].name
  virtual_network_id    = module.network[0].vnet_id
  resource_group_name   = azurerm_resource_group.project[0].name
  registration_enabled  = false
}

resource "azurerm_private_endpoint" "acr" {
  count               = local.enabled && var.profile == "production_reference" ? 1 : 0
  name                = "${var.project_name}-acr-pe"
  location            = var.location
  resource_group_name = azurerm_resource_group.project[0].name
  subnet_id           = module.network[0].private_endpoints_subnet_id
  private_service_connection {
    name                           = "acr-private-link"
    private_connection_resource_id = azurerm_container_registry.images[0].id
    subresource_names              = ["registry"]
    is_manual_connection           = false
  }
  private_dns_zone_group {
    name                 = "acr-dns"
    private_dns_zone_ids = [azurerm_private_dns_zone.acr[0].id]
  }
  tags       = local.tags
  depends_on = [azurerm_private_dns_zone_virtual_network_link.acr]
}

resource "azurerm_kubernetes_cluster" "aks" {
  count                             = local.enabled ? 1 : 0
  name                              = "${var.project_name}-aks"
  location                          = var.location
  resource_group_name               = azurerm_resource_group.project[0].name
  dns_prefix                        = "${var.project_name}-aks"
  private_cluster_enabled           = var.profile == "production_reference"
  private_dns_zone_id               = var.profile == "production_reference" ? "System" : null
  role_based_access_control_enabled = true
  local_account_disabled            = true
  sku_tier                          = var.profile == "lab" ? "Free" : "Standard"
  default_node_pool {
    name                        = "system"
    node_count                  = var.profile == "lab" ? 1 : 3
    vm_size                     = "Standard_D2s_v5"
    vnet_subnet_id              = module.network[0].aks_subnet_id
    temporary_name_for_rotation = "sysrotate"
  }
  identity {
    type         = "UserAssigned"
    identity_ids = [azurerm_user_assigned_identity.aks[0].id]
  }
  network_profile {
    network_plugin    = "azure"
    network_policy    = "azure"
    load_balancer_sku = "standard"
    outbound_type     = "loadBalancer"
  }
  oms_agent { log_analytics_workspace_id = azurerm_log_analytics_workspace.logs[0].id }
  tags       = local.tags
  depends_on = [azurerm_role_assignment.aks_acr_pull]
}

resource "azurerm_private_dns_zone" "postgres" {
  count               = local.enabled && var.enable_managed_postgres ? 1 : 0
  name                = "privatelink.postgres.database.azure.com"
  resource_group_name = azurerm_resource_group.project[0].name
  tags                = local.tags
}

resource "azurerm_private_dns_zone_virtual_network_link" "postgres" {
  count                 = local.enabled && var.enable_managed_postgres ? 1 : 0
  name                  = "${var.project_name}-postgres-link"
  private_dns_zone_name = azurerm_private_dns_zone.postgres[0].name
  virtual_network_id    = module.network[0].vnet_id
  resource_group_name   = azurerm_resource_group.project[0].name
  registration_enabled  = false
}

resource "azurerm_postgresql_flexible_server" "database" {
  count                         = local.enabled && var.enable_managed_postgres ? 1 : 0
  name                          = var.postgres_server_name
  resource_group_name           = azurerm_resource_group.project[0].name
  location                      = var.location
  version                       = "16"
  delegated_subnet_id           = module.network[0].postgres_subnet_id
  private_dns_zone_id           = azurerm_private_dns_zone.postgres[0].id
  public_network_access_enabled = false
  administrator_login           = var.postgres_admin_login
  administrator_password        = var.postgres_admin_password
  sku_name                      = var.profile == "lab" ? "B_Standard_B1ms" : "GP_Standard_D2s_v3"
  storage_mb                    = 32768
  backup_retention_days         = var.profile == "lab" ? 7 : 35
  zone                          = var.profile == "lab" ? "1" : "1"
  tags                          = local.tags
  depends_on                    = [azurerm_private_dns_zone_virtual_network_link.postgres]
}

resource "azurerm_eventhub_namespace" "stream" {
  count                         = local.enabled && var.enable_event_hubs ? 1 : 0
  name                          = "${var.project_name}-events"
  location                      = var.location
  resource_group_name           = azurerm_resource_group.project[0].name
  sku                           = "Standard"
  capacity                      = 1
  public_network_access_enabled = var.profile == "lab"
  tags                          = local.tags
}

resource "azurerm_eventhub" "transactions" {
  count             = local.enabled && var.enable_event_hubs ? 1 : 0
  name              = "transaction-events"
  namespace_id      = azurerm_eventhub_namespace.stream[0].id
  partition_count   = 2
  message_retention = 1
}

resource "azurerm_private_dns_zone" "eventhubs" {
  count               = local.enabled && var.enable_event_hubs && var.profile == "production_reference" ? 1 : 0
  name                = "privatelink.servicebus.windows.net"
  resource_group_name = azurerm_resource_group.project[0].name
  tags                = local.tags
}

resource "azurerm_private_dns_zone_virtual_network_link" "eventhubs" {
  count                 = local.enabled && var.enable_event_hubs && var.profile == "production_reference" ? 1 : 0
  name                  = "${var.project_name}-eventhubs-link"
  private_dns_zone_name = azurerm_private_dns_zone.eventhubs[0].name
  virtual_network_id    = module.network[0].vnet_id
  resource_group_name   = azurerm_resource_group.project[0].name
  registration_enabled  = false
}

resource "azurerm_private_endpoint" "eventhubs" {
  count               = local.enabled && var.enable_event_hubs && var.profile == "production_reference" ? 1 : 0
  name                = "${var.project_name}-eventhubs-pe"
  location            = var.location
  resource_group_name = azurerm_resource_group.project[0].name
  subnet_id           = module.network[0].private_endpoints_subnet_id
  private_service_connection {
    name                           = "eventhubs-private-link"
    private_connection_resource_id = azurerm_eventhub_namespace.stream[0].id
    subresource_names              = ["namespace"]
    is_manual_connection           = false
  }
  private_dns_zone_group {
    name                 = "eventhubs-dns"
    private_dns_zone_ids = [azurerm_private_dns_zone.eventhubs[0].id]
  }
  tags       = local.tags
  depends_on = [azurerm_private_dns_zone_virtual_network_link.eventhubs]
}

resource "azurerm_key_vault" "secrets" {
  count                         = local.enabled ? 1 : 0
  name                          = "${local.suffix}-kv"
  location                      = var.location
  resource_group_name           = azurerm_resource_group.project[0].name
  tenant_id                     = data.azurerm_client_config.current[0].tenant_id
  sku_name                      = "standard"
  purge_protection_enabled      = var.profile != "lab"
  soft_delete_retention_days    = 7
  rbac_authorization_enabled    = true
  public_network_access_enabled = var.profile == "lab"
  tags                          = local.tags
}

resource "azurerm_private_dns_zone" "vault" {
  count               = local.enabled && var.profile == "production_reference" ? 1 : 0
  name                = "privatelink.vaultcore.azure.net"
  resource_group_name = azurerm_resource_group.project[0].name
  tags                = local.tags
}

resource "azurerm_private_dns_zone_virtual_network_link" "vault" {
  count                 = local.enabled && var.profile == "production_reference" ? 1 : 0
  name                  = "${var.project_name}-vault-link"
  private_dns_zone_name = azurerm_private_dns_zone.vault[0].name
  virtual_network_id    = module.network[0].vnet_id
  resource_group_name   = azurerm_resource_group.project[0].name
  registration_enabled  = false
}

resource "azurerm_private_endpoint" "vault" {
  count               = local.enabled && var.profile == "production_reference" ? 1 : 0
  name                = "${var.project_name}-vault-pe"
  location            = var.location
  resource_group_name = azurerm_resource_group.project[0].name
  subnet_id           = module.network[0].private_endpoints_subnet_id
  private_service_connection {
    name                           = "vault-private-link"
    private_connection_resource_id = azurerm_key_vault.secrets[0].id
    subresource_names              = ["vault"]
    is_manual_connection           = false
  }
  private_dns_zone_group {
    name                 = "vault-dns"
    private_dns_zone_ids = [azurerm_private_dns_zone.vault[0].id]
  }
  tags       = local.tags
  depends_on = [azurerm_private_dns_zone_virtual_network_link.vault]
}

data "azurerm_client_config" "current" {
  count = local.enabled ? 1 : 0
}

resource "cloudflare_ruleset" "banking_no_cache" {
  count       = var.enable_cloudflare_rules ? 1 : 0
  zone_id     = var.cloudflare_zone_id
  name        = "Banking API no-cache"
  description = "Never cache sensitive banking API responses."
  kind        = "zone"
  phase       = "http_request_cache_settings"
  rules = [{
    action            = "set_cache_settings"
    expression        = "starts_with(http.request.uri.path, \"/api/\")"
    description       = "Disable cache for all API responses"
    enabled           = true
    action_parameters = { cache = false }
  }]
}

resource "random_id" "tunnel_secret" {
  count       = var.enable_cloudflare_tunnel ? 1 : 0
  byte_length = 32
}

resource "cloudflare_zero_trust_tunnel_cloudflared" "origin" {
  count         = var.enable_cloudflare_tunnel ? 1 : 0
  account_id    = var.cloudflare_account_id
  name          = "${var.project_name}-origin"
  config_src    = "cloudflare"
  tunnel_secret = random_id.tunnel_secret[0].b64_std
}

resource "cloudflare_zero_trust_tunnel_cloudflared_config" "origin" {
  count      = var.enable_cloudflare_tunnel ? 1 : 0
  account_id = var.cloudflare_account_id
  tunnel_id  = cloudflare_zero_trust_tunnel_cloudflared.origin[0].id
  config = {
    ingress = [
      { hostname = var.cloudflare_hostname, service = var.cloudflare_origin_service },
      { service = "http_status:404" }
    ]
  }
}

resource "cloudflare_dns_record" "tunnel" {
  count   = var.enable_cloudflare_tunnel ? 1 : 0
  zone_id = var.cloudflare_zone_id
  name    = var.cloudflare_hostname
  type    = "CNAME"
  content = "${cloudflare_zero_trust_tunnel_cloudflared.origin[0].id}.cfargotunnel.com"
  proxied = true
  ttl     = 1
}
