#!/usr/bin/env python3
"""Build a polished 16:9 widescreen PowerPoint (.pptx) presentation from JSON."""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path
from typing import Any

from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.util import Inches, Pt

SLIDE_WIDTH_IN = 13.333
SLIDE_HEIGHT_IN = 7.5
MARGIN_X_IN = 0.75
CONTENT_WIDTH_IN = SLIDE_WIDTH_IN - (2 * MARGIN_X_IN)
FONT_FAMILY = "Arial"

THEMES: dict[str, dict[str, str]] = {
    "dark": {
        "bg": "#0B1120",
        "surface": "#131C31",
        "surface_alt": "#1B263B",
        "border": "#2A3950",
        "text_primary": "#F8FAFC",
        "text_secondary": "#CBD5E1",
        "text_muted": "#94A3B8",
        "accent": "#38BDF8",
        "accent_2": "#818CF8",
        "accent_3": "#34D399",
    },
    "light": {
        "bg": "#F8FAFC",
        "surface": "#FFFFFF",
        "surface_alt": "#F1F5F9",
        "border": "#CBD5E1",
        "text_primary": "#0F172A",
        "text_secondary": "#334155",
        "text_muted": "#64748B",
        "accent": "#2563EB",
        "accent_2": "#7C3AED",
        "accent_3": "#059669",
    },
}


def hex_to_rgb(value: str) -> RGBColor:
    cleaned = value.strip().lstrip("#")
    if len(cleaned) != 6:
        raise ValueError(f"Invalid hex color: {value!r}")
    return RGBColor(int(cleaned[0:2], 16), int(cleaned[2:4], 16), int(cleaned[4:6], 16))


def resolve_theme(deck_spec: dict[str, Any], slide_spec: dict[str, Any] | None = None) -> dict[str, RGBColor]:
    theme_name = (slide_spec or {}).get("theme") or deck_spec.get("theme") or "dark"
    if theme_name not in THEMES:
        raise ValueError(f"Unsupported theme {theme_name!r}. Choose from: {', '.join(THEMES)}")
    palette = dict(THEMES[theme_name])
    accent_override = (slide_spec or {}).get("accent_color") or deck_spec.get("accent_color")
    if accent_override:
        palette["accent"] = accent_override
    return {k: hex_to_rgb(v) for k, v in palette.items()}


def resolve_image_path(raw_path: str, json_dir: Path) -> Path:
    candidate = Path(raw_path)
    if candidate.is_file():
        return candidate
    rel_to_json = json_dir / candidate
    if rel_to_json.is_file():
        return rel_to_json
    raise FileNotFoundError(f"Screenshot file not found: {raw_path}")


def set_slide_background(slide: Any, color: RGBColor) -> None:
    fill = slide.background.fill
    fill.solid()
    fill.fore_color.rgb = color


def add_rect(
    slide: Any,
    x: float,
    y: float,
    w: float,
    h: float,
    fill_color: RGBColor | None = None,
    border_color: RGBColor | None = None,
    border_pt: float = 1.0,
    rounded: bool = False,
    corner_radius: float = 0.03,
) -> Any:
    shape_type = MSO_SHAPE.ROUNDED_RECTANGLE if rounded else MSO_SHAPE.RECTANGLE
    shape = slide.shapes.add_shape(shape_type, Inches(x), Inches(y), Inches(w), Inches(h))
    shape.shadow.inherit = False
    if rounded and shape.adjustments:
        shape.adjustments[0] = corner_radius

    if fill_color is not None:
        shape.fill.solid()
        shape.fill.fore_color.rgb = fill_color
    else:
        shape.fill.background()

    if border_color is not None:
        shape.line.color.rgb = border_color
        shape.line.width = Pt(border_pt)
    else:
        shape.line.fill.background()
    return shape


def add_textbox(
    slide: Any,
    x: float,
    y: float,
    w: float,
    h: float,
    text: str = "",
    font_size: float = 14,
    color: RGBColor | None = None,
    bold: bool = False,
    align: PP_ALIGN = PP_ALIGN.LEFT,
    anchor: MSO_ANCHOR = MSO_ANCHOR.TOP,
    font_family: str = FONT_FAMILY,
    line_spacing: float = 1.15,
) -> Any:
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame
    tf.word_wrap = True
    tf.vertical_anchor = anchor
    tf.margin_left = Inches(0)
    tf.margin_right = Inches(0)
    tf.margin_top = Inches(0)
    tf.margin_bottom = Inches(0)

    if text:
        p = tf.paragraphs[0]
        p.alignment = align
        p.line_spacing = line_spacing
        run = p.add_run()
        run.text = text
        run.font.name = font_family
        run.font.size = Pt(font_size)
        run.font.bold = bold
        if color is not None:
            run.font.color.rgb = color
    return box


def populate_bullets(
    text_frame: Any,
    bullets: list[str],
    palette: dict[str, RGBColor],
    font_size: float = 15.0,
    space_after_pt: float = 12.0,
    font_family: str = FONT_FAMILY,
    bullet_char: str = "▸  ",
    accent_color: RGBColor | None = None,
) -> None:
    text_frame.word_wrap = True
    text_frame.margin_left = Inches(0)
    text_frame.margin_right = Inches(0)
    text_frame.margin_top = Inches(0)
    text_frame.margin_bottom = Inches(0)

    marker_color = accent_color or palette["accent"]
    for idx, raw_item in enumerate(bullets):
        item = str(raw_item).strip()
        p = text_frame.paragraphs[0] if idx == 0 else text_frame.add_paragraph()
        p.alignment = PP_ALIGN.LEFT
        p.line_spacing = 1.2
        p.space_after = Pt(space_after_pt if idx < len(bullets) - 1 else 0)

        marker = p.add_run()
        marker.text = bullet_char
        marker.font.name = font_family
        marker.font.size = Pt(font_size)
        marker.font.bold = True
        marker.font.color.rgb = marker_color

        # Bold concise "Label: description" prefixes while keeping URLs intact.
        colon_idx = item.find(": ")
        if 0 < colon_idx <= 32 and "://" not in item[: colon_idx + 3]:
            lead = p.add_run()
            lead.text = item[: colon_idx + 1]
            lead.font.name = font_family
            lead.font.size = Pt(font_size)
            lead.font.bold = True
            lead.font.color.rgb = palette["text_primary"]

            rest = p.add_run()
            rest.text = item[colon_idx + 1 :]
            rest.font.name = font_family
            rest.font.size = Pt(font_size)
            rest.font.bold = False
            rest.font.color.rgb = palette["text_secondary"]
        else:
            body = p.add_run()
            body.text = item
            body.font.name = font_family
            body.font.size = Pt(font_size)
            body.font.bold = False
            body.font.color.rgb = palette["text_secondary"]


def add_framed_screenshot(
    slide: Any,
    img_path: Path,
    box_x: float,
    box_y: float,
    box_w: float,
    box_h: float,
    palette: dict[str, RGBColor],
    padding: float = 0.11,
) -> None:
    """Scale screenshot proportionally to fit inside box and wrap in a subtle border frame."""
    with Image.open(img_path) as img:
        img_w_px, img_h_px = img.size

    if img_w_px <= 0 or img_h_px <= 0:
        raise ValueError(f"Invalid image dimensions for {img_path}: {img_w_px}x{img_h_px}")

    max_img_w = max(0.5, box_w - (2 * padding))
    max_img_h = max(0.5, box_h - (2 * padding))
    scale = min(max_img_w / img_w_px, max_img_h / img_h_px)

    render_w = img_w_px * scale
    render_h = img_h_px * scale

    frame_w = render_w + (2 * padding)
    frame_h = render_h + (2 * padding)
    frame_x = box_x + (box_w - frame_w) / 2
    frame_y = box_y + (box_h - frame_h) / 2

    add_rect(
        slide,
        frame_x,
        frame_y,
        frame_w,
        frame_h,
        fill_color=palette["surface_alt"],
        border_color=palette["border"],
        border_pt=1.25,
        rounded=True,
        corner_radius=0.02,
    )

    slide.shapes.add_picture(
        str(img_path),
        Inches(frame_x + padding),
        Inches(frame_y + padding),
        width=Inches(render_w),
        height=Inches(render_h),
    )


def add_chrome(
    slide: Any,
    slide_spec: dict[str, Any],
    deck_spec: dict[str, Any],
    palette: dict[str, RGBColor],
    slide_num: int,
    total_slides: int,
    font_family: str,
) -> float:
    """Add top accent stripe, header block, and footer bar. Returns content start Y."""
    # Full-width top accent stripe
    add_rect(slide, 0.0, 0.0, SLIDE_WIDTH_IN, 0.06, fill_color=palette["accent"])

    eyebrow = str(slide_spec.get("eyebrow") or slide_spec.get("tag") or "").strip()
    title = str(slide_spec.get("title") or "").strip()
    subtitle = str(slide_spec.get("subtitle") or "").strip()

    y_cursor = 0.34
    if eyebrow:
        add_textbox(
            slide,
            MARGIN_X_IN,
            y_cursor,
            CONTENT_WIDTH_IN,
            0.24,
            text=eyebrow.upper(),
            font_size=10.5,
            color=palette["accent"],
            bold=True,
            font_family=font_family,
        )
        y_cursor += 0.25

    if title:
        add_textbox(
            slide,
            MARGIN_X_IN,
            y_cursor,
            CONTENT_WIDTH_IN,
            0.52,
            text=title,
            font_size=26,
            color=palette["text_primary"],
            bold=True,
            font_family=font_family,
        )
        y_cursor += 0.54

    if subtitle:
        add_textbox(
            slide,
            MARGIN_X_IN,
            y_cursor,
            CONTENT_WIDTH_IN,
            0.32,
            text=subtitle,
            font_size=13,
            color=palette["text_muted"],
            bold=False,
            font_family=font_family,
        )
        y_cursor += 0.34

    # Crisp accent bar + subtle rule beneath header
    add_rect(slide, MARGIN_X_IN, y_cursor + 0.04, 0.85, 0.045, fill_color=palette["accent"])
    add_rect(
        slide,
        MARGIN_X_IN + 0.95,
        y_cursor + 0.06,
        CONTENT_WIDTH_IN - 0.95,
        0.012,
        fill_color=palette["border"],
    )

    # Footer divider + metadata + slide number
    footer_y = 6.98
    add_rect(slide, MARGIN_X_IN, footer_y - 0.08, CONTENT_WIDTH_IN, 0.012, fill_color=palette["border"])
    footer_label = str(slide_spec.get("footer") or deck_spec.get("footer") or deck_spec.get("title") or "").strip()
    if footer_label:
        add_textbox(
            slide,
            MARGIN_X_IN,
            footer_y,
            9.5,
            0.28,
            text=footer_label,
            font_size=10,
            color=palette["text_muted"],
            font_family=font_family,
        )

    add_textbox(
        slide,
        SLIDE_WIDTH_IN - MARGIN_X_IN - 1.8,
        footer_y,
        1.8,
        0.28,
        text=f"{slide_num:02d} / {total_slides:02d}",
        font_size=10,
        color=palette["text_muted"],
        bold=True,
        align=PP_ALIGN.RIGHT,
        font_family=font_family,
    )

    return y_cursor + 0.24


def render_title_slide(
    slide: Any,
    slide_spec: dict[str, Any],
    deck_spec: dict[str, Any],
    palette: dict[str, RGBColor],
    font_family: str,
) -> None:
    set_slide_background(slide, palette["bg"])

    # Geometric accent panels on top and right edge
    add_rect(slide, 0.0, 0.0, SLIDE_WIDTH_IN, 0.08, fill_color=palette["accent"])
    add_rect(slide, 11.75, 0.08, 1.583, SLIDE_HEIGHT_IN - 0.08, fill_color=palette["surface"])
    add_rect(slide, 11.75, 0.08, 0.06, SLIDE_HEIGHT_IN - 0.08, fill_color=palette["accent_2"])
    add_rect(slide, 12.18, 1.25, 0.72, 0.08, fill_color=palette["accent"])
    add_rect(slide, 12.18, 1.48, 0.45, 0.08, fill_color=palette["accent_3"])

    eyebrow = str(slide_spec.get("eyebrow") or slide_spec.get("tag") or "").strip()
    if eyebrow:
        add_textbox(
            slide,
            0.95,
            1.35,
            10.2,
            0.34,
            text=eyebrow.upper(),
            font_size=12,
            color=palette["accent"],
            bold=True,
            font_family=font_family,
        )

    title = str(slide_spec.get("title") or deck_spec.get("title") or "Presentation").strip()
    add_textbox(
        slide,
        0.95,
        1.82,
        10.3,
        1.95,
        text=title,
        font_size=44,
        color=palette["text_primary"],
        bold=True,
        anchor=MSO_ANCHOR.BOTTOM,
        font_family=font_family,
        line_spacing=1.1,
    )

    add_rect(slide, 0.95, 3.98, 1.45, 0.07, fill_color=palette["accent"])

    subtitle = str(slide_spec.get("subtitle") or "").strip()
    if subtitle:
        add_textbox(
            slide,
            0.95,
            4.25,
            10.1,
            1.25,
            text=subtitle,
            font_size=20,
            color=palette["text_secondary"],
            bold=False,
            font_family=font_family,
            line_spacing=1.25,
        )

    raw_meta = slide_spec.get("metadata") or slide_spec.get("footer") or ""
    if isinstance(raw_meta, list):
        meta_text = "   •   ".join(str(item).strip() for item in raw_meta if str(item).strip())
    elif isinstance(raw_meta, dict):
        meta_text = "   •   ".join(f"{k}: {v}" for k, v in raw_meta.items())
    else:
        meta_text = str(raw_meta).strip()

    if meta_text:
        add_rect(slide, 0.95, 6.18, 10.2, 0.015, fill_color=palette["border"])
        add_textbox(
            slide,
            0.95,
            6.34,
            10.2,
            0.45,
            text=meta_text,
            font_size=12.5,
            color=palette["text_muted"],
            font_family=font_family,
        )


def render_split_screenshot_slide(
    slide: Any,
    slide_spec: dict[str, Any],
    deck_spec: dict[str, Any],
    palette: dict[str, RGBColor],
    slide_num: int,
    total_slides: int,
    json_dir: Path,
    font_family: str,
) -> None:
    set_slide_background(slide, palette["bg"])
    content_y = add_chrome(slide, slide_spec, deck_spec, palette, slide_num, total_slides, font_family)

    raw_img = slide_spec.get("screenshot") or slide_spec.get("image")
    if not raw_img:
        raise ValueError(f"Slide {slide_num} (split_screenshot) requires 'screenshot' or 'image'")
    img_path = resolve_image_path(str(raw_img), json_dir)

    image_pos = str(slide_spec.get("image_position") or "right").lower()
    available_h = 6.76 - content_y

    if image_pos == "left":
        img_x, img_w = MARGIN_X_IN, 6.88
        text_x, text_w = MARGIN_X_IN + img_w + 0.36, CONTENT_WIDTH_IN - img_w - 0.36
    else:
        text_x, text_w = MARGIN_X_IN, 4.62
        img_x, img_w = MARGIN_X_IN + text_w + 0.36, CONTENT_WIDTH_IN - text_w - 0.36

    # Left (or right) text column card
    add_rect(
        slide,
        text_x,
        content_y,
        text_w,
        available_h,
        fill_color=palette["surface"],
        border_color=palette["border"],
        border_pt=1.0,
        rounded=True,
        corner_radius=0.025,
    )

    bullets = [str(b) for b in (slide_spec.get("bullets") or []) if str(b).strip()]
    lead_note = str(slide_spec.get("lead") or "").strip()

    inner_x = text_x + 0.28
    inner_y = content_y + 0.28
    inner_w = text_w - 0.56
    inner_h = available_h - 0.56

    if lead_note:
        add_textbox(
            slide,
            inner_x,
            inner_y,
            inner_w,
            0.55,
            text=lead_note,
            font_size=13.5,
            color=palette["accent"],
            bold=True,
            font_family=font_family,
        )
        inner_y += 0.60
        inner_h -= 0.60

    if bullets:
        font_sz = 15.0 if len(bullets) <= 4 else 13.5
        gap_pt = 16.0 if len(bullets) <= 4 else 10.0
        box = add_textbox(slide, inner_x, inner_y, inner_w, inner_h, font_family=font_family)
        populate_bullets(
            box.text_frame,
            bullets,
            palette,
            font_size=font_sz,
            space_after_pt=gap_pt,
            font_family=font_family,
        )

    caption = str(slide_spec.get("caption") or "").strip()
    img_box_h = available_h - (0.36 if caption else 0.0)
    add_framed_screenshot(slide, img_path, img_x, content_y, img_w, img_box_h, palette)

    if caption:
        add_textbox(
            slide,
            img_x,
            content_y + img_box_h + 0.06,
            img_w,
            0.28,
            text=caption,
            font_size=10.5,
            color=palette["text_muted"],
            align=PP_ALIGN.CENTER,
            font_family=font_family,
        )


def render_full_screenshot_slide(
    slide: Any,
    slide_spec: dict[str, Any],
    deck_spec: dict[str, Any],
    palette: dict[str, RGBColor],
    slide_num: int,
    total_slides: int,
    json_dir: Path,
    font_family: str,
) -> None:
    set_slide_background(slide, palette["bg"])
    content_y = add_chrome(slide, slide_spec, deck_spec, palette, slide_num, total_slides, font_family)

    raw_img = slide_spec.get("screenshot") or slide_spec.get("image")
    if not raw_img:
        raise ValueError(f"Slide {slide_num} (full_screenshot) requires 'screenshot' or 'image'")
    img_path = resolve_image_path(str(raw_img), json_dir)

    caption = str(slide_spec.get("caption") or "").strip()
    available_h = 6.76 - content_y - (0.34 if caption else 0.0)
    add_framed_screenshot(slide, img_path, MARGIN_X_IN, content_y, CONTENT_WIDTH_IN, available_h, palette)

    if caption:
        add_textbox(
            slide,
            MARGIN_X_IN,
            content_y + available_h + 0.06,
            CONTENT_WIDTH_IN,
            0.28,
            text=caption,
            font_size=11,
            color=palette["text_muted"],
            align=PP_ALIGN.CENTER,
            font_family=font_family,
        )


def render_architecture_cards_slide(
    slide: Any,
    slide_spec: dict[str, Any],
    deck_spec: dict[str, Any],
    palette: dict[str, RGBColor],
    slide_num: int,
    total_slides: int,
    font_family: str,
) -> None:
    set_slide_background(slide, palette["bg"])
    content_y = add_chrome(slide, slide_spec, deck_spec, palette, slide_num, total_slides, font_family)

    cards = slide_spec.get("cards") or []
    if not cards:
        raise ValueError(f"Slide {slide_num} (architecture_cards) requires a non-empty 'cards' list")

    num_cards = len(cards)
    gap = 0.30 if num_cards <= 3 else 0.22
    card_w = (CONTENT_WIDTH_IN - gap * (num_cards - 1)) / num_cards
    card_h = 6.74 - content_y

    accent_cycle = [palette["accent"], palette["accent_2"], palette["accent_3"]]

    for idx, card in enumerate(cards):
        card_x = MARGIN_X_IN + idx * (card_w + gap)
        card_accent = accent_cycle[idx % len(accent_cycle)]
        if card.get("accent_color"):
            card_accent = hex_to_rgb(str(card["accent_color"]))

        add_rect(
            slide,
            card_x,
            content_y,
            card_w,
            card_h,
            fill_color=palette["surface"],
            border_color=palette["border"],
            border_pt=1.0,
            rounded=True,
            corner_radius=0.025,
        )
        # Top accent bar inside card
        add_rect(slide, card_x + 0.02, content_y + 0.02, card_w - 0.04, 0.08, fill_color=card_accent)

        inner_x = card_x + 0.26
        inner_w = card_w - 0.52
        y_ptr = content_y + 0.24

        badge = str(card.get("tag") or card.get("badge") or f"0{idx + 1}").strip()
        add_textbox(
            slide,
            inner_x,
            y_ptr,
            inner_w,
            0.24,
            text=badge.upper(),
            font_size=10,
            color=card_accent,
            bold=True,
            font_family=font_family,
        )
        y_ptr += 0.28

        card_title = str(card.get("title") or "").strip()
        add_textbox(
            slide,
            inner_x,
            y_ptr,
            inner_w,
            0.62,
            text=card_title,
            font_size=17.5 if num_cards <= 3 else 15.5,
            color=palette["text_primary"],
            bold=True,
            font_family=font_family,
            line_spacing=1.15,
        )
        y_ptr += 0.66

        add_rect(slide, inner_x, y_ptr, inner_w, 0.015, fill_color=palette["border"])
        y_ptr += 0.20

        footer_badge = str(card.get("footer") or card.get("metric") or "").strip()
        body_bottom = content_y + card_h - (0.58 if footer_badge else 0.26)
        body_h = max(1.0, body_bottom - y_ptr)

        bullets = card.get("bullets") or card.get("points") or card.get("items") or []
        description = str(card.get("description") or "").strip()

        if bullets:
            bullet_list = [str(b) for b in bullets if str(b).strip()]
            font_sz = 13.5 if (num_cards <= 3 and len(bullet_list) <= 4) else 12.5
            box = add_textbox(slide, inner_x, y_ptr, inner_w, body_h, font_family=font_family)
            populate_bullets(
                box.text_frame,
                bullet_list,
                palette,
                font_size=font_sz,
                space_after_pt=11.0,
                font_family=font_family,
                bullet_char="▪  ",
                accent_color=card_accent,
            )
        elif description:
            add_textbox(
                slide,
                inner_x,
                y_ptr,
                inner_w,
                body_h,
                text=description,
                font_size=14,
                color=palette["text_secondary"],
                font_family=font_family,
                line_spacing=1.25,
            )

        if footer_badge:
            pill_y = content_y + card_h - 0.48
            add_rect(
                slide,
                inner_x,
                pill_y,
                inner_w,
                0.30,
                fill_color=palette["surface_alt"],
                border_color=palette["border"],
                border_pt=0.75,
                rounded=True,
                corner_radius=0.12,
            )
            add_textbox(
                slide,
                inner_x + 0.10,
                pill_y + 0.03,
                inner_w - 0.20,
                0.24,
                text=footer_badge,
                font_size=10,
                color=card_accent,
                bold=True,
                align=PP_ALIGN.CENTER,
                anchor=MSO_ANCHOR.MIDDLE,
                font_family=font_family,
            )


def attach_notes(slide: Any, slide_spec: dict[str, Any]) -> None:
    raw_notes = slide_spec.get("notes")
    if not raw_notes:
        return
    if isinstance(raw_notes, list):
        notes_text = "\n".join(str(line) for line in raw_notes)
    else:
        notes_text = str(raw_notes)
    notes_slide = slide.notes_slide
    notes_slide.notes_text_frame.text = notes_text


def build_presentation(input_json: Path, output_pptx: Path) -> None:
    with input_json.open("r", encoding="utf-8") as f:
        deck_spec = json.load(f)

    slides_spec = deck_spec.get("slides")
    if not isinstance(slides_spec, list) or not slides_spec:
        raise ValueError("Input JSON must contain a non-empty 'slides' array.")

    prs = Presentation()
    prs.slide_width = Inches(SLIDE_WIDTH_IN)
    prs.slide_height = Inches(SLIDE_HEIGHT_IN)
    blank_layout = prs.slide_layouts[6]

    font_family = str(deck_spec.get("font") or FONT_FAMILY)
    total_slides = len(slides_spec)
    json_dir = input_json.resolve().parent

    for idx, slide_spec in enumerate(slides_spec, start=1):
        layout_type = str(slide_spec.get("layout") or "").strip()
        palette = resolve_theme(deck_spec, slide_spec)
        slide = prs.slides.add_slide(blank_layout)

        if layout_type == "title":
            render_title_slide(slide, slide_spec, deck_spec, palette, font_family)
        elif layout_type == "split_screenshot":
            render_split_screenshot_slide(
                slide, slide_spec, deck_spec, palette, idx, total_slides, json_dir, font_family
            )
        elif layout_type == "full_screenshot":
            render_full_screenshot_slide(
                slide, slide_spec, deck_spec, palette, idx, total_slides, json_dir, font_family
            )
        elif layout_type == "architecture_cards":
            render_architecture_cards_slide(
                slide, slide_spec, deck_spec, palette, idx, total_slides, font_family
            )
        else:
            raise ValueError(
                f"Slide {idx} has unsupported layout {layout_type!r}. "
                "Supported layouts: title, split_screenshot, full_screenshot, architecture_cards."
            )

        attach_notes(slide, slide_spec)

    output_pptx.parent.mkdir(parents=True, exist_ok=True)
    prs.save(str(output_pptx))


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Generate a widescreen 16:9 PowerPoint (.pptx) deck from a slides JSON spec."
    )
    parser.add_argument("input_json", type=Path, help="Path to slides JSON specification")
    parser.add_argument("output_pptx", type=Path, help="Path to output .pptx file")
    args = parser.parse_args(argv)

    if not args.input_json.is_file():
        print(f"Error: input JSON not found: {args.input_json}", file=sys.stderr)
        return 1

    try:
        build_presentation(args.input_json, args.output_pptx)
    except Exception as exc:
        print(f"Error building presentation: {exc}", file=sys.stderr)
        return 1

    print(f"Generated presentation: {args.output_pptx}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
