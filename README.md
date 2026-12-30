# Hinglish Fast Voice Pack (YouTube Voiceover)

[![Open In Colab](https://colab.research.google.com/assets/colab-badge.svg)](https://colab.research.google.com/github/abhipro180708-lang/hinglish-voice-pack/blob/main/youtube_voiceover_colab.ipynb)

Ye kit aapko **15–25 second** ki apni real voice recording se ek reusable **Voice Pack** banane aur usse **free Google Colab GPU** par **48kHz YouTube voiceover** generate karne ke liye ready files deta hai.

> **Engine:** `VoxCPM2` (OpenBMB) — **Apache-2.0 license** (monetized / commercial YouTube ke liye safe), Hindi + English (Hinglish) bina language tag ke naturally bolta hai, aur 48kHz studio-quality audio deta hai.

---

## Folder Mein Kya Hai?

- [`recording_script_hinglish.txt`](recording_script_hinglish.txt) — 3 short scripts (`neutral`, `energetic`, `storytelling`)
- [`clean_voice_pack.py`](clean_voice_pack.py) — Raw phone/mic audio ko clean, trim aur `-16 LUFS` normalize karne ka script (`ffmpeg` based)
- [`youtube_voiceover_colab.ipynb`](youtube_voiceover_colab.ipynb) — Ready-to-run Google Colab notebook (Steps 1–5 voiceover generator + **Step 6 Web App & Mobile APK API server**)
- [`android-app/`](android-app/) — Native Android app source (`Text to My Voice`) — compiled [**`TextToMyVoice.apk` (Direct Download)**](https://github.com/abhipro180708-lang/hinglish-voice-pack/raw/main/TextToMyVoice.apk)

---

## 📱 Android APK (`TextToMyVoice.apk`) Kaise Use Karein?

1. [**`TextToMyVoice.apk` download**](https://github.com/abhipro180708-lang/hinglish-voice-pack/raw/main/TextToMyVoice.apk) karke phone mein install karein.
2. **My Real Voice (Colab — Permanent Link):**
   - Free [ngrok.com](https://dashboard.ngrok.com/) account banayein → **Authtoken** copy karein → **Domains** se 1 free static domain (`your-name.ngrok-free.app`) claim karein.
   - Colab ke **left sidebar → 🔑 Secrets** mein ye 2 add karein (aur Notebook access ON karein): `NGROK_AUTHTOKEN` aur `NGROK_DOMAIN`.
   - Colab ke **Step 1 → 2 → 3 → 6** run karein — har baar **wahi same permanent link** milega!
   - App mein 1 baar paste karein aur **Save & Test** dabayein. Phir seedha text likhein → **Generate My Voice** → Play / Save / Share!
   - *(Secrets blank chhod dein to automatic temporary `trycloudflare.com` link ban jayega.)*
3. **Offline Phone TTS (Bonus):** Bina internet/Colab ke phone ki built-in voice se instant text-to-voice test/export karne ke liye **Offline Phone TTS** tab chunein. *(Note: Real cloned voice GPU model `VoxCPM2` par chalti hai, isliye uske liye Colab link zaroori hai.)*

---

## 3-Step Quick Start

### Step 1: Voice Pack Record Karein
1. `recording_script_hinglish.txt` kholein aur quiet room mein kam se kam **`neutral.wav`** (15–25 sec) record karein.
2. Phone ke voice recorder se bhi record kar sakte hain (`.m4a`, `.mp3`, `.wav` sab chalega).
3. Bonus: `energetic` (YouTube hook/intro) aur `storytelling` clips bhi bana sakte hain.

### Step 2: Audio Clean Karein
Apne PC par `ffmpeg` install hone par:
```bash
python3 clean_voice_pack.py raw_neutral.m4a voice_pack/neutral.wav
```
Ya saari files ek saath:
```bash
python3 clean_voice_pack.py --input-dir raw_clips --output-dir voice_pack
```
*(PC par Python/`ffmpeg` nahi hai? Koi dikkat nahi — `youtube_voiceover_colab.ipynb` ke andar **built-in audio cleaner** diya hai!)*

### Step 3: Google Colab Par Voiceover Banayein
1. [Google Colab](https://colab.research.google.com/) open karein → **Upload notebook** → `youtube_voiceover_colab.ipynb` upload karein.
2. Menu se: **Runtime → Change runtime type → T4 GPU** select karein.
3. Cells ko ek-ek karke run karein:
   - Apni cleaned `.wav` clip upload karein.
   - Apni YouTube script paste karein.
   - Final `.wav` (48kHz) aur `.mp3` voiceover download karein!

---

## Best Hinglish Quality Tips
- **Devanagari + English mix** likhein (best pronunciation!):
  - Good: `आज हम बात करेंगे AI tools के बारे में जो आपका time बचाएंगे।`
  - Okay: `Aaj hum baat karenge AI tools ke baare mein.` *(kabhi-kabhi Roman Hindi words English accent mein padh sakta hai)*
- **Ultimate Cloning mode** use karein: jab aap `neutral.wav` ke saath uska exact transcript (`prompt_text`) bhi dete hain, to aapki asli rhythm aur accent aur zyada accurately copy hota hai.
- **Lamba script:** Notebook automatically sentence-by-sentence todta hai aur natural pauses ke saath jodta hai.
- **YouTube policy:** Apni khud ki voice clone karna allowed hai, bas realistic synthetic/altered audio ke liye YouTube ke AI disclosure rules check karke follow karein.
