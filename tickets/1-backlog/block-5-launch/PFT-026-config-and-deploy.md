# PFT-026 — Configure and deploy the first hosted version

**Block:** 5 — Launch and protect data
**Status:** backlog
**Size:** L
**Prerequisites:** PFT-025

## Purpose

Run the finished v1 safely as a small hosted application with a documented, repeatable deployment.

## Tasks

- [ ] Externalize database credentials, application secret, and environment-specific URLs/configuration
- [ ] Verify no live secrets are committed in current configuration
- [ ] Configure production session cookies and host/HTTPS settings appropriately
- [ ] Choose a simple hosting option with PostgreSQL
- [ ] Document a repeatable deployment and migration procedure
- [ ] Build and start the application in production mode locally or in a production-like environment
- [ ] Deploy and verify HTTPS, sign-in, account setup, snapshot creation, and history readback end to end
- [ ] Evaluate lightweight CI checks against setup and maintenance cost; implement only if worthwhile
- [ ] Keep automatic deployment optional and host-dependent

## Acceptance criteria

- [ ] Production starts with secrets supplied outside the repository
- [ ] The hosted app is served over HTTPS with secure session-cookie settings
- [ ] Database migrations can be applied repeatably during deployment
- [ ] The complete core workflow works on the hosted instance
- [ ] Deployment steps are documented and can be repeated
- [ ] CI/deployment automation decisions are explicit; no generalized pipeline is introduced without need

## Notes

- Manual but documented deployment is acceptable for v1.
- CI checks are a nice-to-have, not a launch prerequisite.
- Never commit production secrets.
