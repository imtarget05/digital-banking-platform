terraform {
  required_version = ">= 1.6.0, < 2.0.0"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "= 6.75.0"
    }
  }
}

provider "aws" {
  region                      = var.aws_region
  skip_metadata_api_check     = true
  skip_credentials_validation = false
  skip_requesting_account_id  = false

  endpoints {
    sts            = var.emulator_endpoint
    iam            = var.emulator_endpoint
    s3             = var.emulator_endpoint
    sqs            = var.emulator_endpoint
    sns            = var.emulator_endpoint
    secretsmanager = var.emulator_endpoint
    cloudwatch     = var.emulator_endpoint
    cloudwatchlogs = var.emulator_endpoint
  }

  s3_use_path_style = true

  default_tags {
    tags = {
      project     = "digital-banking-platform"
      profile     = "aws-emulator"
      environment = "local"
    }
  }

}
