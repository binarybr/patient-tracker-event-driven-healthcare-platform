#!/usr/bin/env bash
#
# One-time bootstrap for a fresh EC2 host (Amazon Linux 2023 or Ubuntu 22.04+).
# Installs Docker + the Compose plugin + git. Java/Maven are NOT installed — the
# deploy script builds the service jars inside a throwaway Maven container, so the
# host only needs Docker.
#
# Usage (on the EC2 box):
#   curl -fsSL <raw-url>/deploy/aws-ec2-bootstrap.sh | bash      # or scp + run
#   # then log out / back in (or `newgrp docker`) so the docker group applies.
#
# Recommended instance: t3.large (8 GB) — the full stack is ~13 containers + 8 JVMs.
# On a 4 GB box, add swap first (see the commented block at the bottom).

set -euo pipefail

if [ -r /etc/os-release ]; then . /etc/os-release; else echo "Cannot detect OS"; exit 1; fi
echo ">> Detected: ${PRETTY_NAME:-$ID}"

install_amazon_linux() {
  sudo dnf -y update
  sudo dnf -y install docker git
  # Compose v2 plugin
  sudo mkdir -p /usr/libexec/docker/cli-plugins
  sudo curl -fsSL "https://github.com/docker/compose/releases/latest/download/docker-compose-linux-$(uname -m)" \
    -o /usr/libexec/docker/cli-plugins/docker-compose
  sudo chmod +x /usr/libexec/docker/cli-plugins/docker-compose
  sudo systemctl enable --now docker
  sudo usermod -aG docker "$USER"
}

install_ubuntu() {
  sudo apt-get update
  sudo apt-get install -y ca-certificates curl gnupg git
  sudo install -m 0755 -d /etc/apt/keyrings
  curl -fsSL https://download.docker.com/linux/ubuntu/gpg | sudo gpg --dearmor -o /etc/apt/keyrings/docker.gpg
  sudo chmod a+r /etc/apt/keyrings/docker.gpg
  echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.gpg] \
https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "$VERSION_CODENAME") stable" \
    | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
  sudo apt-get update
  sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-compose-plugin
  sudo systemctl enable --now docker
  sudo usermod -aG docker "$USER"
}

case "$ID" in
  amzn)            install_amazon_linux ;;
  ubuntu|debian)   install_ubuntu ;;
  *) echo "Unsupported distro '$ID'. Install Docker + compose plugin + git manually."; exit 1 ;;
esac

echo
echo ">> Done. Versions:"
docker --version || true
docker compose version || true
git --version || true
echo
echo ">> IMPORTANT: log out and back in (or run 'newgrp docker') so you can run docker without sudo."

# ── Optional: add 4 GB swap (recommended on 4 GB instances to avoid OOM during build) ──
#   sudo fallocate -l 4G /swapfile && sudo chmod 600 /swapfile \
#     && sudo mkswap /swapfile && sudo swapon /swapfile \
#     && echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
