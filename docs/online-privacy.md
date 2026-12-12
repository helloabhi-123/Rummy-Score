# RummyScore online privacy

Development implementation, 2026-12-05. Review this notice and supply a real
support/deletion contact before public deployment; no live operator contact is
configured yet.

- Offline scoreboards and backups remain on the user's device unless the user
  exports/shares them. The game service does not receive the offline Room database.
- Online play sends a chosen table name, guest identity, room membership, commands
  and cards to the service. It stores authoritative hands/deck order, results,
  hashed session tokens, move receipt hashes and timeout/restart events. Only a
  seated player's own hand is sent to that player. Other players see public table
  names, presence, card counts, public cards and results. The service operator and
  anyone with database/backup access can access private game state.
- Bearer credentials are encrypted with Android Keystore on the device and hashed
  on the server. TLS protects production transport; server storage is not application
  encrypted. Restrict server access and use encrypted host disks/private backups.
- IP addresses are processed temporarily for rate limiting. Application request
  bodies, bearer tokens, hands and room codes are not logged by the supplied
  deployment. A hosting provider can have its own network/access logging policy.
- Guest credentials expire after seven days. Rooms become inaccessible after
  24 hours without activity. Hourly maintenance deletes server room records inactive
  for over 30 days, expired sessions and old unreferenced identities. Backups are
  separate; the operator must configure retention and deletion for them.
- Clearing local history does not delete server rooms. Ending a guest session on
  the device does not instantly erase server records; their retention still applies.
  There is no verified cross-device account recovery or admin data portal yet.
- The game is a private social points prototype; payments and money wagering are
  not implemented. This document describes behavior, not a completed legal review.
