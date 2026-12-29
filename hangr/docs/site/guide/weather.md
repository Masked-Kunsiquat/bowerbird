# Weather

With the forecast on, Hangr fills in the weather for suggestions. It also saves it with the outfit when you tap **Wear today** on a suggestion, or log an outfit for today in the journal. The check mark in **Outfits** and **Log wear** on a single piece don't save the weather. The forecast is off until you turn it on.

1. Open **Settings** and turn on **Show weather forecast**.
2. Allow the approximate location. Hangr never asks for the exact one.
3. Choose °C or °F.

## Weather service

| Service | Where | Needs |
|---|---|---|
| **Open-Meteo** (the default, "OpenMeteo" in the app) | Worldwide | Nothing |
| **NWS** | United States | Nothing |
| **Google** | Google's coverage | Your own API key |

The service you choose gets your approximate location when Hangr needs a new forecast, at most every three hours unless you change the service or clear the forecast. Your Google key is stored encrypted and stays out of backups.

**Clear cached forecast** deletes the last forecast and the location it was for.

You can also leave this off and type the temperatures in yourself.
