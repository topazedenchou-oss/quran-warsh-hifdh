#!/usr/bin/env python3
"""
Génère la base SQLite complète `quran_warsh.db` pour Room (`createFromAsset`)
à partir du dataset officiel KFGQPC Warsh 'an Nafi' (`scripts/cache/warshData_v10.json` :
114 sourates, 604 pages, 6 214 versets).
"""

import json
import re
import sqlite3
from pathlib import Path

ROOT_DIR = Path(__file__).resolve().parent.parent
JSON_PATH = ROOT_DIR / "scripts" / "cache" / "warshData_v10.json"
DB_PATH = ROOT_DIR / "app" / "src" / "main" / "assets" / "databases" / "quran_warsh.db"

# Plages Unicode des diacritiques arabes et signes spécifiques au Mushaf / Warsh
DIACRITICS_PATTERN = re.compile(r"[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
TRAILING_AYAH_NUM_PATTERN = re.compile(r"[\s\u00A0]*[\u0660-\u0669]+\s*$")
NON_ARABIC_LETTERS_PATTERN = re.compile(r"[^\u0621-\u064A]")


def normalize_warsh(text: str) -> str:
    """Normalise un mot arabe Warsh pour le matching vocal."""
    cleaned = DIACRITICS_PATTERN.sub("", text)
    cleaned = (
        cleaned.replace("أ", "ا")
        .replace("إ", "ا")
        .replace("آ", "ا")
        .replace("ٱ", "ا")
        .replace("ة", "ه")
        .replace("ى", "ي")
        .replace("ؤ", "و")
        .replace("ئ", "ي")
    )
    cleaned = NON_ARABIC_LETTERS_PATTERN.sub("", cleaned)
    return cleaned.strip()


def clean_ayah_text(raw_text: str) -> str:
    """Supprime le numéro de verset en fin de chaîne (ex. '\\xa0١')."""
    return TRAILING_AYAH_NUM_PATTERN.sub("", raw_text).strip()


def compute_hizb_thumn(ayah_idx_zero_based: int, total_ayahs: int) -> tuple[int, int]:
    """Calcule hizb (1..60) et thumn (1..8) de manière uniforme sur les 480 thumns."""
    global_thumn = min(479, (ayah_idx_zero_based * 480) // max(1, total_ayahs))
    hizb = (global_thumn // 8) + 1
    thumn = (global_thumn % 8) + 1
    return hizb, thumn


def parse_page_range(raw_page: object) -> tuple[int, int]:
    """Parse une page simple ('1') ou une plage ('85-86')."""
    parts = [int(p.strip()) for p in str(raw_page).split("-") if p.strip()]
    if len(parts) == 1:
        return parts[0], parts[0]
    return parts[0], parts[-1]


def build_database() -> None:
    if not JSON_PATH.exists():
        raise FileNotFoundError(f"Dataset manquant : {JSON_PATH}")

    with JSON_PATH.open("r", encoding="utf-8") as f:
        raw_ayahs = json.load(f)

    total_ayahs = len(raw_ayahs)

    DB_PATH.parent.mkdir(parents=True, exist_ok=True)
    if DB_PATH.exists():
        DB_PATH.unlink()

    conn = sqlite3.connect(DB_PATH)
    cur = conn.cursor()

    cur.executescript(
        """
        CREATE TABLE surahs (
            id INTEGER NOT NULL PRIMARY KEY,
            nameAr TEXT NOT NULL,
            nameFr TEXT NOT NULL,
            ayahCountWarsh INTEGER NOT NULL,
            startPage INTEGER NOT NULL
        );

        CREATE TABLE ayahs (
            id INTEGER NOT NULL PRIMARY KEY,
            surahId INTEGER NOT NULL,
            ayahNumber INTEGER NOT NULL,
            pageNumber INTEGER NOT NULL,
            hizb INTEGER NOT NULL,
            thumn INTEGER NOT NULL
        );

        CREATE TABLE words (
            id INTEGER NOT NULL PRIMARY KEY,
            ayahId INTEGER NOT NULL,
            pageNumber INTEGER NOT NULL,
            lineNumber INTEGER NOT NULL,
            wordIndex INTEGER NOT NULL,
            textWarsh TEXT NOT NULL,
            textNormalized TEXT NOT NULL
        );

        CREATE INDEX index_words_pageNumber_lineNumber ON words (pageNumber, lineNumber);
        CREATE INDEX index_words_ayahId ON words (ayahId);

        CREATE TABLE ayah_audio_map (
            warshAyahId INTEGER NOT NULL PRIMARY KEY,
            mp3FileCode TEXT NOT NULL,
            sequenceOrder INTEGER NOT NULL
        );

        CREATE TABLE hifdh_sessions (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            targetType TEXT NOT NULL,
            targetId INTEGER NOT NULL,
            accuracyPct REAL NOT NULL,
            missedWordIds TEXT NOT NULL,
            timestamp INTEGER NOT NULL
        );
        """
    )

    # Regrouper les métadonnées des 114 sourates
    surahs_meta: dict[int, dict] = {}
    for item in raw_ayahs:
        s_id = int(item["sura_no"])
        page_num, _ = parse_page_range(item["page"])
        if s_id not in surahs_meta:
            surahs_meta[s_id] = {
                "id": s_id,
                "nameAr": item["sura_name_ar"].strip(),
                "nameFr": item["sura_name_en"].strip(),
                "ayahCountWarsh": 0,
                "startPage": page_num,
            }
        surahs_meta[s_id]["ayahCountWarsh"] += 1
        if page_num < surahs_meta[s_id]["startPage"]:
            surahs_meta[s_id]["startPage"] = page_num

    cur.executemany(
        "INSERT INTO surahs (id, nameAr, nameFr, ayahCountWarsh, startPage) VALUES (?, ?, ?, ?, ?)",
        [
            (s["id"], s["nameAr"], s["nameFr"], s["ayahCountWarsh"], s["startPage"])
            for s in sorted(surahs_meta.values(), key=lambda x: x["id"])
        ],
    )

    ayah_rows = []
    audio_rows = []
    word_rows = []
    word_id = 1

    for idx, item in enumerate(raw_ayahs):
        ayah_id = int(item["id"])
        surah_id = int(item["sura_no"])
        ayah_num = int(item["aya_no"])
        page_start, page_end = parse_page_range(item["page"])
        line_start = int(item["line_start"])
        line_end = int(item["line_end"])
        hizb, thumn = compute_hizb_thumn(idx, total_ayahs)

        ayah_rows.append((ayah_id, surah_id, ayah_num, page_start, hizb, thumn))
        # En Warsh, Al-Fatihah (sourate 1) commence à "الحمد لله" (verset 1 = 001002 sur EveryAyah)
        if surah_id == 1:
            mapped_ayah = min(7, ayah_num + 1)
            audio_code = f"001{mapped_ayah:03d}"
        else:
            audio_code = f"{surah_id:03d}{ayah_num:03d}"
        audio_rows.append((ayah_id, audio_code, 1))

        cleaned_text = clean_ayah_text(item["aya_text"])
        tokens = [t for t in cleaned_text.split() if t.strip()]
        token_count = max(1, len(tokens))

        if page_end > page_start:
            # Verset à cheval sur 2 pages : répartir sur (page_start, line_start..15) puis (page_end, 1..line_end)
            lines_p1 = max(1, 15 - line_start + 1)
            lines_p2 = max(1, line_end)
            total_lines = lines_p1 + lines_p2
            for w_idx_zero, token in enumerate(tokens):
                slot = (w_idx_zero * total_lines) // token_count
                if slot < lines_p1:
                    w_page = page_start
                    w_line = min(15, line_start + slot)
                else:
                    w_page = page_end
                    w_line = min(15, 1 + (slot - lines_p1))
                word_rows.append(
                    (word_id, ayah_id, w_page, w_line, w_idx_zero + 1, token, normalize_warsh(token))
                )
                word_id += 1
        else:
            line_end_clamped = max(line_start, line_end)
            line_span = line_end_clamped - line_start + 1
            for w_idx_zero, token in enumerate(tokens):
                line_num = line_start + (w_idx_zero * line_span) // token_count
                line_num = min(line_end_clamped, max(line_start, line_num))
                word_rows.append(
                    (word_id, ayah_id, page_start, line_num, w_idx_zero + 1, token, normalize_warsh(token))
                )
                word_id += 1

    cur.executemany(
        "INSERT INTO ayahs (id, surahId, ayahNumber, pageNumber, hizb, thumn) VALUES (?, ?, ?, ?, ?, ?)",
        ayah_rows,
    )
    cur.executemany(
        "INSERT INTO ayah_audio_map (warshAyahId, mp3FileCode, sequenceOrder) VALUES (?, ?, ?)",
        audio_rows,
    )
    cur.executemany(
        """
        INSERT INTO words (id, ayahId, pageNumber, lineNumber, wordIndex, textWarsh, textNormalized)
        VALUES (?, ?, ?, ?, ?, ?, ?)
        """,
        word_rows,
    )

    conn.commit()
    conn.close()
    print(
        f"Database generated: {DB_PATH} | Surahs: {len(surahs_meta)}, "
        f"Ayahs: {len(ayah_rows)}, Words: {len(word_rows)}"
    )


if __name__ == "__main__":
    build_database()
