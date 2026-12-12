output "notification_queue_url" {
  value = aws_sqs_queue.transaction_notifications.url
}

output "notification_dlq_arn" {
  value = aws_sqs_queue.transaction_notifications_dlq.arn
}

output "notification_topic_arn" {
  value = aws_sns_topic.transaction_notifications.arn
}

output "placeholder_secret_arn" {
  value = aws_secretsmanager_secret.adapter_placeholder.arn
}

output "cloudwatch_log_group_name" {
  value = aws_cloudwatch_log_group.adapter_lab.name
}

output "iam_role_arn" {
  value = aws_iam_role.resource_api_lab.arn
}
