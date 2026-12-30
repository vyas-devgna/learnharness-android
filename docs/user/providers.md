---
title: Providers and model setup
---

# Providers and model setup

The phone hosts LearnHarness. Your selected provider generates model responses. Provider availability, account requirements, billing, and usage quotas depend on that provider.

## Connect a provider

| Connection | Where to start | What to expect |
| --- | --- | --- |
| ChatGPT subscription | **Settings → Providers → ChatGPT** | Finish the browser sign-in on the same phone. Return to the app and check the connection status. |
| GitHub Copilot or Grok subscription | Open the named connection under **Providers** | Follow the device-code or sign-in instructions shown in the app. Account and region eligibility can vary. |
| Provider API key | Select the provider under **Providers** and enter its key | The provider can charge API usage even if you also pay for a chat subscription. LearnHarness stores the key in its private profile. |
| OpenAI-compatible endpoint | Open the custom provider controls | Add the endpoint and credentials you control. See [custom provider limits](../custom-providers.md) before using it for attachments or background work. |

Subscription connections and API keys are separate. A failed subscription request does not silently fall back to API-key billing. For a failed sign-in, see [Troubleshooting](troubleshooting.md).

## Choose models

- **Strong** starts new conversations and is the default for teaching. Existing sessions can have their own selected model.
- **Cheap** provides a lower-cost option for background roles. Check **Settings → Agent** for how roles are assigned.
- **Vision** provides a model for image-capable work. Choose a model that supports image input when you want to use that workflow.

Choose models from the catalog exposed by your connected provider. Start with one simple text lesson before importing large documents or changing several settings at once.
