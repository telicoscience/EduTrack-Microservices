variable "environment" { type = string }
variable "monthly_budget_limit_usd" { type = number }
variable "budget_alert_emails" { type = list(string) }
variable "enable_off_hours_schedule" { type = bool }
variable "target_instance_id" { type = string }

# Monthly FinOps guardrail with 50%, 80%, and 100% spend alerts (Issue #77)
resource "aws_budgets_budget" "monthly" {
  name              = "edutrack-${var.environment}-monthly-budget"
  budget_type       = "COST"
  limit_amount      = tostring(var.monthly_budget_limit_usd)
  limit_unit        = "USD"
  time_unit         = "MONTHLY"
  time_period_start = "2027-01-01_00:00"

  notification {
    comparison_operator        = "GREATER_THAN"
    threshold                  = 50
    threshold_type             = "PERCENTAGE"
    notification_type          = "ACTUAL"
    subscriber_email_addresses = var.budget_alert_emails
  }

  notification {
    comparison_operator        = "GREATER_THAN"
    threshold                  = 80
    threshold_type             = "PERCENTAGE"
    notification_type          = "FORECASTED"
    subscriber_email_addresses = var.budget_alert_emails
  }

  notification {
    comparison_operator        = "GREATER_THAN"
    threshold                  = 100
    threshold_type             = "PERCENTAGE"
    notification_type          = "FORECASTED"
    subscriber_email_addresses = var.budget_alert_emails
  }
}

# Optional off-hours EC2 stop/start EventBridge schedule (e.g., stop 02:00 UTC, start 11:00 UTC Mon-Fri)
resource "aws_iam_role" "scheduler" {
  count = var.enable_off_hours_schedule ? 1 : 0
  name  = "edutrack-${var.environment}-ec2-scheduler-role"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect    = "Allow"
        Action    = "sts:AssumeRole"
        Principal = { Service = "scheduler.amazonaws.com" }
      }
    ]
  })
}

resource "aws_iam_role_policy" "scheduler_ec2" {
  count = var.enable_off_hours_schedule ? 1 : 0
  name  = "edutrack-${var.environment}-ec2-start-stop"
  role  = aws_iam_role.scheduler[0].id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect   = "Allow"
        Action   = ["ec2:StartInstances", "ec2:StopInstances"]
        Resource = ["arn:aws:ec2:*:*:instance/${var.target_instance_id}"]
      }
    ]
  })
}

resource "aws_scheduler_schedule" "stop_nightly" {
  count = var.enable_off_hours_schedule ? 1 : 0
  name  = "edutrack-${var.environment}-stop-nightly"

  flexible_time_window {
    mode = "OFF"
  }

  schedule_expression = "cron(0 2 * * ? *)"

  target {
    arn      = "arn:aws:scheduler:::aws-sdk:ec2:stopInstances"
    role_arn = aws_iam_role.scheduler[0].arn
    input    = jsonencode({ InstanceIds = [var.target_instance_id] })
  }
}

resource "aws_scheduler_schedule" "start_morning" {
  count = var.enable_off_hours_schedule ? 1 : 0
  name  = "edutrack-${var.environment}-start-morning"

  flexible_time_window {
    mode = "OFF"
  }

  schedule_expression = "cron(0 11 ? * MON-FRI *)"

  target {
    arn      = "arn:aws:scheduler:::aws-sdk:ec2:startInstances"
    role_arn = aws_iam_role.scheduler[0].arn
    input    = jsonencode({ InstanceIds = [var.target_instance_id] })
  }
}

output "budget_name" {
  value = aws_budgets_budget.monthly.name
}
