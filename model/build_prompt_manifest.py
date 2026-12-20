"""Create a reproducible prompt manifest for building a licensed RIKSDO dataset."""
import argparse
import json
from pathlib import Path

SCENES = [
("coastal_dawn", "Cinematic wide shot of a quiet Indian coastline at dawn, fishing boats near shore, golden sunrise haze, realistic reflections, 35mm film composition, no text or watermark.", "Gentle waves roll toward shore, a boat rocks slightly, and the camera slowly pushes in.", "Quiet Indian coastline at dawn with fishing boats, golden haze, gentle waves and a slow camera push-in."),
("monsoon_market", "Covered Indian market street during monsoon rain, colorful awnings, wet pavement reflecting warm shop lights, documentary realism, no readable signs or watermark.", "Rain falls, distant shoppers move under awnings, reflections shimmer, and the camera tracks forward.", "Indian market during monsoon rain, shoppers under colorful awnings and warm lights reflected on wet pavement."),
("hill_station_train", "Passenger train winding through lush green Indian hills, layered misty mountains, soft daylight, cinematic landscape photography, no text or watermark.", "Train travels along a curved track as mist drifts; camera pans smoothly to follow.", "Passenger train curves through misty green hills as clouds drift and the camera follows."),
("old_city_evening", "Old Indian city lane at blue hour, historic stone architecture, warm window lights, distant pedestrians, cinematic wide-angle realism, no legible text.", "Pedestrians walk in the distance, warm lights glow, and the camera glides forward.", "Old Indian city lane at blue hour with historic stone buildings, warm lights and distant pedestrians."),
("desert_dunes", "Golden Rajasthan desert dunes in late afternoon, long shadows, distant camel caravan, atmospheric dust, cinematic natural light, no text.", "Fine sand moves in the breeze, caravan walks slowly, and the camera moves laterally.", "Camel caravan crosses golden Rajasthan dunes as wind moves sand and camera tracks laterally."),
("tea_estate", "Western Ghats tea gardens after rainfall, green tea rows, low clouds, diffused light, cinematic aerial perspective, realistic landscape.", "Clouds drift over tea hills, leaves sway, and the camera slowly rises and pulls back.", "Clouds drift over Western Ghats tea gardens while leaves sway and camera rises."),
("river_boat", "Wooden boat on a calm Kerala river at sunrise, coconut palms, delicate mist, warm natural light, realistic reflections, cinematic composition.", "Boat glides across the river, ripples spread, palms sway, and camera follows at water level.", "Wooden boat glides along a Kerala river at sunrise, leaving ripples beneath swaying palms."),
("festival_lanterns", "Indian courtyard at night lit by traditional oil lamps and hanging lanterns, distant silhouettes, warm amber light, cinematic depth, no text.", "Flames flicker, lanterns sway, distant silhouettes move, and camera tilts upward.", "Indian courtyard glows with oil lamps and lanterns as flames flicker and silhouettes move."),
("forest_waterfall", "Tall waterfall in lush Indian forest, mist catching morning sunlight, mossy rocks and rich foliage, cinematic photorealistic wide shot.", "Water cascades, mist drifts through sunbeams, leaves move, and camera pushes closer.", "Forest waterfall pours over mossy rocks as mist drifts through sunbeams and leaves sway."),
("city_rooftops", "Modern Indian city rooftops after sunset, skyline lights, violet-blue twilight, realistic atmospheric perspective, no logos or text.", "City lights illuminate, clouds move, and camera makes a smooth panoramic sweep.", "Modern Indian skyline transitions into night as lights appear and camera pans across rooftops."),
("village_windmill", "Rural Indian village and green fields with distant wind turbines under monsoon clouds, cinematic natural color, realistic wide shot.", "Turbines rotate, crops ripple, clouds move, and camera advances along a field path.", "Wind turbines turn above rural fields as crops ripple and monsoon clouds move."),
("snow_mountain", "Himalayan valley with snow-covered peaks and clear alpine lake in soft morning light, cinematic landscape with realistic depth.", "Thin clouds drift around peaks, lake ripples, and camera slowly pushes toward the valley.", "Snow-covered Himalayan peaks reflect in an alpine lake as clouds drift and camera moves forward."),
]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", default="data/prompts/scene_manifest.jsonl")
    args = parser.parse_args()
    output = Path(args.out)
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("w", encoding="utf-8") as stream:
        for scene_id, image_prompt, motion_prompt, caption in SCENES:
            row = {
                "id": scene_id,
                "image_filename": f"{scene_id}.jpg",
                "video_filename": f"{scene_id}.mp4",
                "image_prompt": image_prompt,
                "video_motion_prompt": motion_prompt,
                "caption": caption,
            }
            stream.write(json.dumps(row, ensure_ascii=False) + "\n")
    print(f"Wrote {len(SCENES)} scene prompts to {output}")
    print("Prompts only: generate permitted media, then place it in data/images/ and data/videos/.")
    print("Save the matching caption as data/captions/<scene_id>.txt.")
    print("This manifest is not a generated or trained dataset.")


if __name__ == "__main__":
    main()
