# EduTrack Terraform Infrastructure as Code (`infra/terraform/`)

> **Financial Guardrail (Sprint 26 / #73 & #77):** Zero cloud resources have been provisioned automatically. Do **not** run `terraform apply` until the project owner approves the monthly ceiling in [ADR 0007](../../docs/adr/0007-cloud-deployment-architecture.md) and supplies an AWS account + `demo.tfvars` locally (never commit `*.tfvars` containing personal emails or account IDs).

---

## 1. Module Structure

```text
infra/terraform/
├── versions.tf          # Terraform >= 1.6 + AWS provider ~> 5.70 + default_tags
├── backend.tf.example   # Remote S3 + DynamoDB encrypted state template
├── variables.tf         # Validated inputs (rejects SSH 0.0.0.0/0, enforces env names)
├── main.tf              # Composes network, compute, and finops modules
├── outputs.tf           # VPC, SG, Instance ID, Elastic IP, Backup S3 ARN, Budget Name
└── modules/
    ├── network/         # VPC, public/private subnets, IGW, least-privilege SG (80/443 only)
    ├── compute/         # EC2 t3.medium (IMDSv2, encrypted gp3), EIP, least-priv SSM+S3 IAM
    └── finops/          # AWS Budgets (50%/80%/100% alerts) + optional off-hours stop/start
```

---

## 2. Offline Validation (No AWS Credentials Required — Runs in CI)

```bash
cd infra/terraform
terraform fmt -check -recursive
terraform init -backend=false
terraform validate
```

---

## 3. Provisioning (`plan` & `apply`) — Owner-Authorized Only

1. Copy `backend.tf.example` to `backend.tf` and configure your private S3 state bucket + DynamoDB lock table.
2. Create an untracked `demo.tfvars` file (ignored by `.gitignore` if named `*.tfvars`):
   ```hcl
   environment              = "demo"
   aws_region               = "us-east-1"
   ami_id                   = "ami-<ubuntu-24-04-lts-id>"
   instance_type            = "t3.medium"
   backup_bucket_name       = "edutrack-demo-backups-<unique-suffix>"
   monthly_budget_limit_usd = 35
   budget_alert_emails      = ["your-email@example.com"]
   enable_off_hours_schedule = true
   ```
3. Review the execution plan before creating any billable resource:
   ```bash
   terraform init
   terraform plan -var-file=demo.tfvars -out=tfplan
   terraform apply tfplan
   ```
4. Point DNS `A` record for `demo.edutrack.telicooliveira.com.br` to the `public_ip` output.

---

## 4. One-Command Teardown (`destroy`) & Idle-Resource Audit (#77)

```bash
cd infra/terraform
terraform destroy -var-file=demo.tfvars
```

### Mandatory Post-Teardown Idle-Resource Checklist
Confirm **zero** residual billable artifacts remain after destroying or pausing an environment:
- [ ] **EC2 Instances:** `aws ec2 describe-instances --filters Name=tag:Project,Values=edutrack` returns `0` running/stopped instances.
- [ ] **Unattached EBS Volumes:** `aws ec2 describe-volumes --filters Name=status,Values=available Name=tag:Project,Values=edutrack` returns `0` volumes (unattached volumes bill continuously).
- [ ] **Unattached Elastic IPs:** `aws ec2 describe-addresses --filters Name=tag:Project,Values=edutrack` returns `0` unassociated EIPs ($0.005/hr idle charge).
- [ ] **Orphaned EBS Snapshots:** Verify no stale snapshots exist beyond retention policy.
- [ ] **Backup S3 Bucket:** Empty and delete bucket if permanently tearing down (or verify 30-day lifecycle expiration rule is active).
- [ ] **Container Registry (GHCR):** Prune untagged/superseded old SHA image packages periodically to stay within GitHub Packages free tier.
