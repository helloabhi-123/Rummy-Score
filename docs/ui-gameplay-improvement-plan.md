# RummyScore UI and gameplay implementation plan

Reviewed the supplied requirements, screenshots, Compose screens, practice model,
Room repository, scoring engine and authoritative Node server. The reference
YouTube video could not be accessed.

1. Reuse the current rules and add explicit eligible-leader and completion results.
   Complete pool games transactionally after the last opponent is eliminated.
   Preserve old records and require reopening before correcting completed games.
2. Add a reusable results dialog over the current table for scorekeeper and practice.
   Retain results after dismissal, expose rankings and details, and keep rewards
   in the existing persisted practice settlement path.
3. Render separated card groups with classification, raw value and actual hand
   penalty. Add touch reorder and group editing while preserving declaration and
   privacy rules. Keep controls scrollable on smaller landscape screens.
4. Allow explicit trusted HTTPS server configuration and share room invitations.
   Reuse sessions, polling, replay protection and server-authoritative results.
   Prepare deployment instructions, without inventing a public endpoint.
5. Add regression checks for completion, ties, group accounting and results.
   Build and test modified flows, inspect the emulator and report remaining
   physical-device, hosting and signing dependencies.
