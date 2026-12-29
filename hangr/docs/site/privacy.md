# Privacy

Hangr has no account, no ads, no analytics and no crash reports. Your wardrobe is stored on your phone, and outfit suggestions and instant answers are worked out there.

Unlike Lattice, Hangr can use the internet. This is everything it's used for.

## What can leave your phone

| What | Goes to | When | How to stop it |
|---|---|---|---|
| Your approximate location | The weather service you chose | When Hangr needs a new forecast | Turn off **Show weather forecast** |
| Your question, the last few messages, and details of your clothes as text | The cloud AI you chose | When a question needs AI | Turn off **AI features**, or choose **On-device** |
| Your API key | The company it belongs to | With each question. Also each time you open Settings with **AI features** on, to list the models: that goes for every key you saved, even if you chose another provider or **On-device**. A Google weather key goes with each Google forecast | Delete the key |
| Your clothes, photos, journal and settings | Your Google account | When Android backs up your phone, if you turned that on | Your phone's backup settings |

**Hangr never sends your photos to a weather or AI service.** They leave the phone only in backups: Android's, or one you export.

## What the full version downloads from Google

- A model that understands dates, when you first open the assistant.
- A model that finds the clothes in a photo, when you first remove a background.
- A model that describes photos for the assistant's search, when you add a photo or use **Enrich descriptions**. Adding a photo uses it even with **AI features** off. It works on the phone, and only on phones that support it.
- Gemini Nano, with AI features on and **On-device** chosen, if your phone supports it and doesn't have it yet.

Google can see that these are downloaded. The part of Google's library that reports how it's used has been removed. The `foss` version has none of these and downloads nothing from Google.

## How it's protected

- **API keys** are encrypted with a key from Android's Keystore, and stay out of every backup.
- **Your clothes, photos and journal** are not encrypted by Hangr itself. Other apps can't read them, and your phone's screen lock protects them.
- **`.hangr` files are not encrypted.** Anyone who has one can open it.

Hangr has no lock of its own: anyone who can use your unlocked phone can open it.

## Check it yourself

The code is [public](https://github.com/Masked-Kunsiquat/bowerbird/tree/main/hangr).
