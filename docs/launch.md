# Launch Linkloom

The Render Blueprint provisions one Free Docker web service in Singapore. It uses a separate Neon PostgreSQL database. Neon Free has no fixed expiration and has storage and compute limits. Render supplies the HTTPS address. The web service sleeps after 15 minutes of inactivity, so the first request can take about a minute. [Render Free plans](https://render.com/docs/free) · [Neon pricing](https://neon.com/pricing)

## 1. Push to GitHub

Create an empty GitHub repository named `linkloom` under your account. Open PowerShell in the extracted `linkloom` folder where you can see `render.yaml`, then run the commands below. Replace `YOUR_USERNAME` with your GitHub username.

```powershell
git init -b main
git add .
git commit -m "Launch Linkloom portfolio project"
git remote add origin https://github.com/YOUR_USERNAME/linkloom.git
git push -u origin main
```

Open the repository’s **Actions** tab and confirm **Verify Linkloom** passes. The workflow runs the backend suite against H2 and PostgreSQL and builds both the React frontend and the Docker image.

## 2. Deploy on Render

1. Create a Neon Free project and open **Connect** to find your database hostname, database name, role, and password.
2. In the Render dashboard, choose **New → Blueprint** and connect your GitHub repository. Use the root `render.yaml` on the `main` branch.
3. Fill in the protected environment fields. Use `postgresql://NEON_HOST/NEON_DATABASE?sslmode=require` for `RENDER_POSTGRES_URL`, the Neon role for `DATABASE_USER`, and its password for `DATABASE_PASSWORD`. For an existing Blueprint, edit those values under the web service’s **Environment** settings. Keep the values out of GitHub.
4. Confirm the web service plan shows **Free**, deploy the Blueprint, and wait for **Live**. Open the generated HTTPS URL and choose **Create an account**.

The Render profile turns off the shared demo account and enables secure session cookies. Its request limits apply per app instance and are shared across users. The Blueprint runs one web instance. To restrict future registrations, set `INVITE_REQUIRED=true` in the web service’s environment. Render generates the `INVITE_CODE` for this purpose.

## 3. Verify the public link

- Open the site from a phone on mobile data and confirm `/api/health` returns `{"status":"ok"}`.
- Create a link to `https://example.com/`. Open the short URL in a private tab and check that the visit appears in analytics. Pause the link, confirm it returns `410`, and resume it.
- Confirm a new visitor can create an account using their name, email, and password. The README also shows the dashboard for visitors browsing the code.
- Add the HTTPS URL and the GitHub repository to your résumé after these checks pass.

## Block a link

The operator can block a specific alias through Neon’s SQL Editor while keeping its analytics.

```sql
UPDATE links
SET blocked = TRUE
WHERE code = 'alias-to-block'
RETURNING code;
```

The short URL returns `410`. The owner can see the blocked status in their workspace and can no longer edit or resume the link.
