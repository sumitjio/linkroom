# Launch Linkloom

The Render Blueprint provisions one Docker web service and one managed PostgreSQL 17 database in Singapore. Render supplies the HTTPS address and generates the registration invite code. Both resources use paid plans so this setup can stay online as a résumé demo. Review the total shown by Render before you approve provisioning. [Render Blueprint guide](https://render.com/docs/infrastructure-as-code), [Render compute plans](https://render.com/docs/compute-plans)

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

1. In the Render dashboard, choose **New → Blueprint** and connect your GitHub repository. Use the root `render.yaml` on the `main` branch.
2. Check the web and database plans and approve the deployment. Wait for the web service to show **Live**.
3. Open the generated HTTPS URL. In the web service’s **Environment** settings, reveal `INVITE_CODE` and use it to create your first account. Share the code privately with people you want to invite. Rotate it in Render if it is disclosed. Existing accounts retain access after rotation.

The Render profile turns off the shared demo account and enables secure session cookies. Its request limits apply per app instance and are shared across users. The Blueprint runs one web instance. Keep registration invite-only for the portfolio launch.

## 3. Verify the public link

- Open the site from a phone on mobile data and confirm `/api/health` returns `{"status":"ok"}`.
- Create a link to `https://example.com/`. Open the short URL in a private tab and check that the visit appears in analytics. Pause the link, confirm it returns `410`, and resume it.
- Confirm an incorrect invite code is rejected. Keep the invite code out of the repository and résumé. The README already shows the dashboard for visitors browsing the code.
- Add the HTTPS URL and the GitHub repository to your résumé after these checks pass.

## Block a link

The operator can block a specific alias through PostgreSQL while keeping its analytics. Use a trusted database connection. The Blueprint disables public database access. If you need to connect from your computer, temporarily add only your own IP to the database’s inbound rules, use the external URL over TLS, then remove the rule. [Render PostgreSQL connections](https://render.com/docs/postgresql-creating-connecting)

```sql
UPDATE links
SET blocked = TRUE
WHERE code = 'alias-to-block'
RETURNING code;
```

The short URL returns `410`. The owner can see the blocked status in their workspace and can no longer edit or resume the link.
