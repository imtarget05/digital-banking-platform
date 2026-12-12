resource "aws_sqs_queue" "transaction_notifications_dlq" {
  name                      = var.notification_dlq_name
  message_retention_seconds = 1209600
}

resource "aws_sqs_queue" "transaction_notifications" {
  name                       = var.notification_queue_name
  visibility_timeout_seconds = 30
  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.transaction_notifications_dlq.arn
    maxReceiveCount     = 4
  })
}

resource "aws_sns_topic" "transaction_notifications" {
  name = "digital-banking-transaction-events-lab"
}

resource "aws_secretsmanager_secret" "adapter_placeholder" {
  name                    = "digital-banking/aws-emulator/adapter-placeholder"
  description             = "Metadata-only synthetic lab secret; no credentials are stored."
  recovery_window_in_days = 0
}

resource "aws_cloudwatch_log_group" "adapter_lab" {
  name              = "/digital-banking/aws-emulator/lab"
  retention_in_days = 1
}

resource "aws_iam_role" "resource_api_lab" {
  name = "digital-banking-emulator-api-lab"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "lambda.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
  description = "Synthetic resource-management API experiment. Emulator IAM is not a security test."
}
