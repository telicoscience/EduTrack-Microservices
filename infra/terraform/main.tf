module "network" {
  source = "./modules/network"

  environment         = var.environment
  vpc_cidr            = var.vpc_cidr
  public_subnet_cidr  = var.public_subnet_cidr
  private_subnet_cidr = var.private_subnet_cidr
  admin_cidr_blocks   = var.admin_cidr_blocks
}

module "compute" {
  source = "./modules/compute"

  environment         = var.environment
  subnet_id           = module.network.public_subnet_id
  security_group_id   = module.network.edge_security_group_id
  instance_type       = var.instance_type
  ami_id              = var.ami_id
  root_volume_size_gb = var.root_volume_size_gb
  backup_bucket_name  = var.backup_bucket_name
  domain_name         = var.domain_name
}

module "finops" {
  source = "./modules/finops"

  environment               = var.environment
  monthly_budget_limit_usd  = var.monthly_budget_limit_usd
  budget_alert_emails       = var.budget_alert_emails
  enable_off_hours_schedule = var.enable_off_hours_schedule
  target_instance_id        = module.compute.instance_id
}
