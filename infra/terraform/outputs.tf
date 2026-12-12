output "profile" { value = var.profile }
output "resource_group_name" { value = var.enable_cloud_resources ? azurerm_resource_group.project[0].name : null }
output "aks_name" { value = var.enable_cloud_resources ? azurerm_kubernetes_cluster.aks[0].name : null }
output "event_hub_namespace" { value = var.enable_cloud_resources && var.enable_event_hubs ? azurerm_eventhub_namespace.stream[0].name : null }
