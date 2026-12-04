# Included visual assets

- Manrope font: SIL Open Font License. Full licence at public/fonts/LICENSE.txt.
- Phosphor icons: retained @phosphor-icons/react package, MIT licence.
- auth-adventure.webp: retained from the user's original application.
- Lisbon film: “Lisbon Aerial” by Aaron Hairston, Pexels. Source https://www.pexels.com/video/lisbon-aerial-19909760/ ; licence https://www.pexels.com/license/ . Silent 18-second derivative, resized to 1600×900 at 24fps. The poster is a frame of the same footage.
- Destination recommendations and generated trip covers: actual Wikipedia/Wikimedia photographs loaded at runtime. Each recommendation links to its file licence. Saved trip covers retain author, licence label and file-page link, visible under Change cover.
- No AI-generated destination images from the prototype are bundled in the integrated app. The user-supplied Canva design remains a visual reference; its image assets were not copied.
- Maps retain OpenStreetMap attribution and the existing Leaflet implementation.

## Recommendation photographs

`public/assets/destinations/` contains photographs of the six recommended destinations, downloaded from Wikimedia Commons. They provide reliable, locally served images while the ranking remains API backed. Full author, original-file and licence references are in `public/assets/destinations/CREDITS.md` and surfaced in Home → About these recommendations & photos.
