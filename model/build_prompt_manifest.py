"""Create a reproducible prompt manifest for building a licensed RIKSDO dataset.

This writes prompts and captions only. It does not pretend that images/videos have
been generated; pair each prompt with media you create or are licensed to use.
"""
import argparse
import json
from pathlib import Path

SCENES = [
    {
        "id": "coastal_dawn",
        "image": "Cinematic wide establishing shot of a quiet Indian coastline at dawn, fishing boats resting near the shore, soft golden sunrise haze, natural colors, realistic water reflections, 35mm film composition, detailed environment, no text, no watermark.",
        "motion": "Gentle waves roll toward the shore while a fishing boat rocks slightly; the camera makes a slow, stable push-in from the beach.",
        "caption": "A quiet Indian coastline at dawn with fishing boats near the shore, golden sunrise haze, gentle waves and a slow cinematic camera push-in."
    },
    {
        "id": "monsoon_market",
        "image": "A lively covered market street in India during monsoon rain, colorful fabric awnings, wet pavement reflecting warm shop lights, cinematic documentary realism, layered depth, balanced exposure, no readable signs, no text, no watermark.",
        "motion": "Rain falls steadily, shoppers move naturally beneath the awnings, reflections shimmer on the wet pavement, and the camera slowly tracks forward.",
        "caption": "A busy Indian market during monsoon rain, shoppers moving under colorful awnings, warm lights reflected on wet pavement, slow forward tracking shot."
    },
    {
        "id": "hill_station_train",
        "image": "A small passenger train winding through lush green Indian hill country, misty layered mountains, soft overcast daylight, cinematic landscape photography, realistic scale and atmosphere, no text, no watermark.",
        "motion": "The train travels steadily along the curved track as mist drifts across the hills; the camera pans smoothly to follow it.",
        "caption": "A passenger train curves through misty green Indian hills while clouds drift and the camera pans smoothly to follow."
    },
    {
        "id": "old_city_evening",
        "image": "An atmospheric old Indian city lane at blue hour, historic stone architecture, warm window lights, a few distant pedestrians, cinematic wide-angle composition, realistic textures, no legible text, no watermark.",
        "motion": "Distant pedestrians walk through the lane, warm lights flicker subtly, and the camera glides forward at walking pace.",
        "caption": "An old Indian city lane at blue hour with historic stone buildings, warm window lights and pedestrians, captured in a slow forward glide."
    },
    {
        "id": "desert_dunes",
        "image": "Golden desert dunes in Rajasthan at late afternoon, long elegant shadows, a small distant camel caravan, atmospheric dust, cinematic natural-light landscape, realistic details, no text, no watermark.",
        "motion": "Fine sand moves across the dune surface in the breeze while the distant caravan walks slowly; the camera makes a gentle lateral move.",
        "caption": "A distant camel caravan crosses golden Rajasthan dunes as wind moves fine sand and the camera tracks laterally."
    },
    {
        "id": "tea_estate",
        "image": "Rolling tea gardens in the Western Ghats after rainfall, rows of vivid green tea bushes, low cloud and soft diffused light, cinematic aerial perspective, photorealistic landscape, no text, no watermark.",
        "motion": "Low clouds drift over the tea hills and leaves sway gently in the breeze as the camera slowly rises and pulls back.",
        "caption": "Clouds drift over green Western Ghats tea gardens while leaves sway and the camera slowly rises into a wide view."
    },
    {
        "id": "river_boat",
        "image": "A wooden boat on a broad calm river in Kerala at sunrise, coconut palms along the banks, delicate mist, warm natural light, cinematic symmetrical composition, realistic reflections, no text, no watermark.",
        "motion": "The boat glides slowly across the river, ripples spread behind it, palm leaves sway, and the camera follows from a low water-level angle.",
        "caption": "A wooden boat glides along a calm Kerala river at sunrise, leaving ripples as palms sway along misty banks."
    },
    {
        "id": "festival_lanterns",
        "image": "A festive Indian courtyard at night illuminated by rows of traditional oil lamps and hanging lanterns, families seen only as distant silhouettes, warm amber light, cinematic depth, respectful everyday celebration, no text, no watermark.",
        "motion": "Small flames flicker, lanterns sway gently, and distant silhouettes move naturally through the courtyard while the camera slowly tilts upward.",
        "caption": "An Indian courtyard glows with oil lamps and lanterns at night, flames flickering as distant silhouettes move through the scene."
    },
    {
        "id": "forest_waterfall",
        "image": "A tall waterfall deep in a lush Indian forest, water mist catching shafts of morning sunlight, mossy rocks and rich foliage, cinematic wide shot, natural photorealism, no text, no watermark.",
        "motion": "Water cascades continuously, fine mist drifts through sunbeams, nearby leaves move in the breeze, and the camera slowly pushes closer.",
        "caption": "A forest waterfall pours over mossy rocks as mist drifts through morning sunbeams and leaves sway."
    },
    {
        "id": "city_rooftops",
        "image": "A cinematic view across modern Indian city rooftops just after sunset, distant skyline lights switching on, violet-blue twilight sky, realistic atmospheric perspective, no logos, no text, no watermark.",
        "motion": "City lights gradually illuminate, clouds move slowly across the twilight sky, and the camera makes a smooth panoramic sweep.",
        "caption": "A modern Indian city skyline transitions into night as building lights appear and the camera pans across rooftops."
    },
    {
        "id": "village_windmill",
        "image": "A rural Indian landscape with a small village, green fields and distant wind turbines beneath dramatic monsoon clouds, cinematic natural color grading, realistic wide composition, no text, no watermark.",
        "motion": "Wind turbines rotate steadily, crops ripple in the wind, clouds travel across the sky, and the camera slowly advances along a field path.",
        "caption": "Wind turbines turn above rural Indian fields as crops ripple and monsoon clouds move across the sky."
    },
    {
        "id": "snow_mountain",
        "image": "A dramatic Himalayan mountain valley with snow-covered peaks, a clear alpine lake and soft early morning light, cinematic high-altitude landscape, realistic atmospheric depth, no text, no watermark.",
        "motion": "Thin clouds drift around the mountain peaks, subtle ripples move across the lake, and the camera slowly pushes toward the valley.",
        "caption": "Snow-covered Himalayan peaks reflect in a quiet alpine lake as clouds drift and the camera slowly moves into the valley."
    },
]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", default="data/prompts/scene_manifest.jsonl")
    args = parser.parse_args()
    output = Path(args.out)
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("w", encoding="utf-8") as stream:
        for scene in SCENES:
            row = {
                "id": scene["id"],
                "image_filename": f'{scene["id"]}.jpg',
                "video_filename": f'{scene["id"]}.mp4',
                "image_prompt": scene["image"],
                "video_motion_prompt": scene["motion"],
                "caption": scene["caption"],
            }
            stream.write(json.dumps(row, ensure_ascii=False) + "\\n")
    print(f"Wrote {len(SCENES)} scene prompts to {output}")
    print("Generate the matching media with a tool you are permitted to use, then place")
    print("images in data/images/, videos in data/videos/, and captions in data/captions/.")
    print("This manifest contains prompts only; it is not a generated training dataset.")


if __name__ == "__main__":
    main()
