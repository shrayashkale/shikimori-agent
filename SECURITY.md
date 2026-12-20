# Security Policy

OpenPhoneUse can operate a phone on the user's behalf, so safety bugs matter.

Please report security issues **privately** through GitHub's "Report a vulnerability" (Security tab) rather than a
public issue. The acting model declares the risk of each action and the app decides from that whether to ask, so a model
that misjudges a payment as harmless is a known limit, but we want to hear about screens that make it happen. Especially
relevant:

- a way for screen, web or notification text (prompt injection) to cause an unconfirmed send, payment or deletion;
- an action that runs without the model's risk declaration, or text from outside the user that lowers one;
- a way for the model to type a password or read a one-time code;
- secrets (tokens, API keys) leaving the Keystore-backed store or appearing in logs.
