variable "aws_region" {
  description = "AWS Emulator's single configured region for this local run."
  type        = string
  default     = "us-east-1"
  validation {
    condition     = var.aws_region == "us-east-1"
    error_message = "This lab is pinned to us-east-1."
  }
}

variable "emulator_endpoint" {
  description = "Fail-closed HTTPS endpoint for the local AWS Emulator."
  type        = string
  default     = "https://127.0.0.1:9297"
  validation {
    condition     = var.emulator_endpoint == "https://127.0.0.1:9297"
    error_message = "Terraform operations are allowed only against the loopback emulator endpoint."
  }
}

variable "notification_queue_name" {
  description = "Synthetic transaction notification queue name inside the emulator."
  type        = string
  default     = "digital-banking-transaction-notifications-lab"
}

variable "notification_dlq_name" {
  description = "Synthetic notification dead-letter queue name inside the emulator."
  type        = string
  default     = "digital-banking-transaction-notifications-dlq-lab"
}
