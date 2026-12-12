# PIXORA website

This folder contains the standalone PIXORA landing page for Vercel. It is plain HTML/CSS/JavaScript and does not depend on the Android app build.

## Deploy to Vercel

1. Import `phoenix001op/PIXORA` into Vercel.
2. In **Project Settings → Build and Deployment**, set **Root Directory** to `website`.
3. Choose **Other** as the framework preset.
4. Leave the build command empty; this is a static HTML site.
5. Deploy.

Only this `website/` folder is used by the Vercel project. The Android app source, Gradle configuration and GitHub Actions workflows are separate.

## APK download

The download button points to the `latest` GitHub Release asset:

`https://github.com/phoenix001op/PIXORA/releases/download/latest/PIXORA.apk`

The repository's APK publishing workflow must complete successfully and upload that asset for the direct download link to work. The website itself is hosted by Vercel; APK builds/releases remain handled by GitHub Actions.

## Screenshots

The camera graphic on the page is an illustrative interface concept, not a screenshot from a physical device. Replace it with real app screenshots when those image files are added to this folder.
