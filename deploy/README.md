# Deploy — single EC2 host (Docker Compose)

Cloud-ready artifacts to run the **whole system** (backend + UI) on one AWS EC2 instance.

## Files
- [`../docker-compose.prod.yml`](../docker-compose.prod.yml) — full hardened stack; only the UI (port 80) is exposed.
- [`../.env.prod.example`](../.env.prod.example) — secrets template (copy to `.env`).
- `aws-ec2-bootstrap.sh` — one-time host setup (Docker + compose plugin + git).
- `deploy.sh` — build jars (in a Maven container) → build images → `up -d`.

## On-host layout
The UI repo must sit **next to** this one (the compose `ui` service builds from `../patient-tracker-microservices-ui`):
```
~/app/
  patient-tracker-microservices/      # this repo  (run deploy from here)
  patient-tracker-microservices-ui/   # the React UI repo
```

## Steps
1. **Launch EC2** — Amazon Linux 2023 or Ubuntu 22.04+, **t3.large (8 GB)** recommended
   (t3.medium works with swap — see the bootstrap script). Security group inbound: **22** (SSH,
   your IP) and **80** (HTTP). Do **not** open 3306/6379/9092/8080 — they stay internal.
2. **Get the code** on the box (both repos, as siblings) — `git clone` each, or `scp`.
3. **Bootstrap (once):**
   ```bash
   bash patient-tracker-microservices/deploy/aws-ec2-bootstrap.sh
   newgrp docker        # or log out/in so docker works without sudo
   ```
4. **Configure secrets:**
   ```bash
   cd patient-tracker-microservices
   cp .env.prod.example .env
   nano .env            # set a strong MYSQL_ROOT_PASSWORD and APP_JWT_SECRET
   ```
5. **Deploy:**
   ```bash
   ./deploy/deploy.sh
   ```
6. **Open** `http://<EC2-public-IP>/` and log in. (Seed demo data with `sample-data/seed.ps1`
   logic, or register an ADMIN via the UI.)

## Update / operate
```bash
git pull              # in both repos
./deploy/deploy.sh    # rebuild + rolling restart
docker compose -f docker-compose.prod.yml logs -f api-gateway
docker compose -f docker-compose.prod.yml down        # stop (add -v to wipe data)
```

## Notes
- **HTTPS:** terminate TLS in front of the box — easiest is an AWS **ALB** + ACM cert, or add a
  Caddy/nginx-proxy container. Then add `"443:443"` to the `ui` service.
- **Email:** set `SMTP_HOST`/`SMTP_PORT` in `.env` (e.g. SES SMTP) for real notification delivery.
- **Persistence:** MySQL/Redis data live in named volumes; `down` keeps them, `down -v` wipes them.
- This is a **single-host** deployment (no HA). For multi-AZ/autoscaling, the ECS Fargate +
  RDS/ElastiCache/MSK path is the next step.
