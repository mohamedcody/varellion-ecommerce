# VARELLION — Full-Stack Hostinger VPS Deployment Guide

هذه الخطوات ترفع **الـ Backend + الـ Frontend + Nginx + HTTPS** معاً على سيرفر Hostinger VPS واحد.

---

## 1. تجهيز السيرفر لأول مرة (Ubuntu 22.04 / 24.04)

```bash
ssh root@<YOUR_VPS_IP>
sudo apt update && sudo apt upgrade -y
sudo apt install -y curl git ufw certbot

# تثبيت Docker + Docker Compose
curl -fsSL https://get.docker.com | sh
sudo systemctl enable --now docker

# تفعيل الفايروول (قفل 8080 و 3000 وفتح 22 و 80 و 443 فقط)
sudo ufw default deny incoming
sudo ufw default allow outgoing
sudo ufw allow 22/tcp
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw --force enable
```

---

## 2. إعداد الدومين (DNS)

من لوحة الدومين (Hostinger / Cloudflare) اعمل **3 سجلات A Record** يشيروا على `<YOUR_VPS_IP>`:
- `@` (الدومين الرئيسي مثل `varellion.com`)
- `www`
- `api` (ليصبح `api.varellion.com`)

---

## 3. نسخ المشروع وتعبئة `.env`

```bash
sudo mkdir -p /opt/varellion
cd /opt/varellion
git clone <YOUR_REPO_URL> .

cp .env.production.example .env
nano .env
```

املأ القيم المطلوبة في `.env`:
- `DOMAIN` و `API_DOMAIN` و `NEXT_PUBLIC_SITE_URL` و `NEXT_PUBLIC_API_URL` و `FRONTEND_URL` و `CORS_ALLOWED_ORIGINS`
- بيانات Supabase (`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`)
- `JWT_SECRET` (ولّده بـ `openssl rand -base64 64`)
- `GOOGLE_CLIENT_ID` و `ADMIN_EMAILS` و `CERTBOT_EMAIL`
- `NEXT_PUBLIC_SUPPORT_PHONE` و `NEXT_PUBLIC_WHATSAPP_URL`
- اترك `NEXT_PUBLIC_ENABLE_ONLINE_PAYMENT=false` (الدفع عند الاستلام فقط حالياً)

```bash
chmod 600 .env
```

---

## 4. تشغيل المشروع + تفعيل شهادة HTTPS

```bash
# 1) بناء وتشغيل Backend + Frontend + Nginx (يبدأ بوضع HTTP تلقائياً)
docker compose -f compose.prod.yml up -d --build

# 2) تأكد أن الثلاث خدمات Up (healthy)
docker compose -f compose.prod.yml ps

# 3) استخراج شهادة SSL المجانية وتفعيل HTTPS تلقائياً
./deploy/init-ssl.sh
```

> لتجديد الشهادة تلقائياً وتحديث Nginx بعد التجديد:
> ```bash
> sudo crontab -e
> # أضف السطر التالي:
> 0 3 * * * certbot renew --quiet --deploy-hook "docker compose -f /opt/varellion/compose.prod.yml restart proxy"
> ```

---

## 5. التحقق بعد الرفع

```bash
curl -I https://<YOUR_DOMAIN>
curl -I https://api.<YOUR_DOMAIN>/actuator/health
# يجب أن يرجع 200 OK
curl -I https://api.<YOUR_DOMAIN>/actuator/env
# يجب أن يرجع 404 Not Found
```
