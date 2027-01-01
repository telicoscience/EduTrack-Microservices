variable "aws_region" {
  description = "AWS region for EduTrack infrastructure"
  type        = string
  default     = "us-east-1"
}

variable "environment" {
  description = "Deployment environment name (demo, staging, prod)"
  type        = string
  default     = "demo"

  validation {
    condition     = contains(["demo", "staging", "prod"], var.environment)
    error_message = "environment must be one of: demo, staging, prod."
  }
}

variable "vpc_cidr" {
  description = "CIDR block for the EduTrack VPC"
  type        = string
  default     = "10.42.0.0/16"
}

variable "public_subnet_cidr" {
  description = "CIDR block for the public ingress subnet"
  type        = string
  default     = "10.42.1.0/24"
}

variable "private_subnet_cidr" {
  description = "CIDR block for the private data/internal subnet"
  type        = string
  default     = "10.42.10.0/24"
}

variable "instance_type" {
  description = "EC2 instance type sized per ADR 0007 (t3.medium for demo, t3.large for pilot)"
  type        = string
  default     = "t3.medium"
}

variable "ami_id" {
  description = "Ubuntu 24.04 LTS AMI ID in the target region (supply via tfvars at apply time)"
  type        = string
  default     = "ami-00000000000000000"
}

variable "root_volume_size_gb" {
  description = "Encrypted gp3 root volume size in GiB"
  type        = number
  default     = 30
}

variable "admin_cidr_blocks" {
  description = "Optional restricted CIDR blocks allowed for SSH (leave empty to rely exclusively on AWS SSM Session Manager)"
  type        = list(string)
  default     = []

  validation {
    condition     = !contains(var.admin_cidr_blocks, "0.0.0.0/0")
    error_message = "SSH must never be opened to 0.0.0.0/0; specify a narrow /32 operator CIDR or use AWS SSM."
  }
}

variable "domain_name" {
  description = "Public HTTPS domain name for the deployment"
  type        = string
  default     = "demo.edutrack.telicooliveira.com.br"
}

variable "backup_bucket_name" {
  description = "Globally unique S3 bucket name for encrypted PostgreSQL backup archives"
  type        = string
  default     = "edutrack-demo-encrypted-backups-placeholder"
}

variable "monthly_budget_limit_usd" {
  description = "Hard monthly FinOps spend ceiling in USD (ADR 0007 / Issue #77)"
  type        = number
  default     = 35
}

variable "budget_alert_emails" {
  description = "Email addresses notified at 50%, 80%, and 100% of monthly budget"
  type        = list(string)
  default     = ["owner@example.invalid"]
}

variable "enable_off_hours_schedule" {
  description = "When true, creates EventBridge schedules to stop non-24/7 instances overnight and restart in the morning"
  type        = bool
  default     = false
}
