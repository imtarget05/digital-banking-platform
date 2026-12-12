variable "name" { type = string }
variable "location" { type = string }
variable "resource_group_name" { type = string }
variable "address_space" { type = string }
variable "aks_prefix" { type = string }
variable "postgres_prefix" { type = string }
variable "tags" { type = map(string) }
