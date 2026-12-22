#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# Ubuntu 22.04 / 24.04 VPS Provisioning Script for 06_Admission_Management
# Run as root or with sudo: sudo bash scripts/setup-vps-ubuntu.sh
# ==============================================================================

DEPLOY_USER="${DEPLOY_USER:-deployer}"
DEPLOY_DIR="${DEPLOY_DIR:-/opt/admission-management}"

if [ "$(id -u)" -ne 0 ]; then
  echo "ERROR: Please run this script with sudo/root privileges."
  exit 1
fi

echo "[1/5] Updating system packages..."
apt-get update -y && apt-get upgrade -y
apt-get install -y ca-certificates curl gnupg ufw fail2ban git

echo "[2/5] Installing Docker Engine & Docker Compose plugin..."
install -m 0755 -d /etc/apt/keyrings
if [ ! -f /etc/apt/keyrings/docker.asc ]; then
  curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
  chmod a+r /etc/apt/keyrings/docker.asc
fi
echo \
  "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu \
  $(. /etc/os-release && echo "${VERSION_CODENAME}") stable" \
  > /etc/apt/sources.list.d/docker.list
apt-get update -y
apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
systemctl enable --now docker

echo "[3/5] Creating non-root deployer user (${DEPLOY_USER})..."
if ! id "${DEPLOY_USER}" &>/dev/null; then
  adduser --disabled-password --gecos "" "${DEPLOY_USER}"
fi
usermod -aG docker "${DEPLOY_USER}"
mkdir -p "/home/${DEPLOY_USER}/.ssh"
chmod 700 "/home/${DEPLOY_USER}/.ssh"
if [ -f /root/.ssh/authorized_keys ] && [ ! -f "/home/${DEPLOY_USER}/.ssh/authorized_keys" ]; then
  cp /root/.ssh/authorized_keys "/home/${DEPLOY_USER}/.ssh/authorized_keys"
fi
chown -R "${DEPLOY_USER}:${DEPLOY_USER}" "/home/${DEPLOY_USER}/.ssh"
[ -f "/home/${DEPLOY_USER}/.ssh/authorized_keys" ] && chmod 600 "/home/${DEPLOY_USER}/.ssh/authorized_keys"

echo "[4/5] Hardening SSH & configuring UFW firewall (22, 80, 443 only)..."
cat > /etc/ssh/sshd_config.d/99-hardening.conf <<'EOF'
PermitRootLogin no
PasswordAuthentication no
PubkeyAuthentication yes
EOF
systemctl reload ssh || systemctl reload sshd

ufw default deny incoming
ufw default allow outgoing
ufw allow 22/tcp
ufw allow 80/tcp
ufw allow 443/tcp
ufw --force enable

echo "[5/5] Preparing deployment directory ${DEPLOY_DIR}..."
mkdir -p "${DEPLOY_DIR}"
chown -R "${DEPLOY_USER}:${DEPLOY_USER}" "${DEPLOY_DIR}"

echo ""
echo "VPS setup complete! Next steps as ${DEPLOY_USER}:"
echo "  1. docker login ghcr.io -u <github-username>"
echo "  2. git clone <your-repo-url> ${DEPLOY_DIR}"
echo "  3. cd ${DEPLOY_DIR} && cp .env.example .env && nano .env"
echo "  4. Add GitHub Secrets: VPS_HOST, VPS_USER=${DEPLOY_USER}, VPS_SSH_KEY, VPS_DEPLOY_DIR=${DEPLOY_DIR}"
echo "  5. Keep Grafana/Prometheus/Kibana private (access via SSH Tunnel: ssh -L 3000:127.0.0.1:3000 ${DEPLOY_USER}@<vps-ip>)"
