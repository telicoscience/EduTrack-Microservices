output "vpc_id" {
  description = "ID of the EduTrack VPC"
  value       = module.network.vpc_id
}

output "edge_security_group_id" {
  description = "Security group allowing HTTPS (443) and HTTP redirect (80) only"
  value       = module.network.edge_security_group_id
}

output "instance_id" {
  description = "EC2 instance ID for EduTrack host"
  value       = module.compute.instance_id
}

output "public_ip" {
  description = "Elastic IP to map via DNS A record for demo.edutrack.telicooliveira.com.br"
  value       = module.compute.public_ip
}

output "backup_bucket_arn" {
  description = "ARN of the encrypted S3 bucket storing AES-256 PostgreSQL backups"
  value       = module.compute.backup_bucket_arn
}

output "monthly_budget_name" {
  description = "AWS Budgets resource enforcing 50%/80%/100% FinOps alerts"
  value       = module.finops.budget_name
}
