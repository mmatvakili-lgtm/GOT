import asyncio, os, edge_tts

VOICE = "en-GB-RyanNeural"  # Deep British cinematic narrator
OUT = "assets/audio/voice"
os.makedirs(OUT, exist_ok=True)

LINES = {
    "end_dawn_1": "For thirty days the sky was black, and the Army of the Dead marched beneath a freezing moon.",
    "end_dawn_3": "Flaming arrows split the blizzard as steel and dragonglass clashed against the endless tide of frost.",
    "end_dawn_4": "Champions met before the burning gate, refusing to yield a single step to the coming dark.",
    "end_dawn_5": "He raised his arms one last time. The line held. His armor cracked in fire and ice, and his legion shattered to snow.",
    "end_dawn_8": "The Long Night is broken, and the realm endures.",
    "end_fallen_1": "The dead poured out of the blizzard in numbers no mortal army could endure.",
    "end_fallen_2": "Flames and frost consumed the battlements as the defenders fought until the last gate splintered.",
    "end_night_1": "No kingdom stood when the dawn should have come. The storm swallowed every horizon.",
    "end_night_4": "He walked through the shattered gates of the last keep, and the silent legions knelt around him.",
    "end_night_5": "The Seven Kingdoms, and everyone who had fought over them, became part of the endless snow.",
    "end_throne_1": "Across muddy plains and burning strongholds, rival armies shattered against your steel.",
    "end_throne_2": "Champions clashed before the final gate until every rival banner lay in the dust.",
    "end_throne_6": "The game of thrones is won.",
    "end_conq_1": "One by one the great houses fell in fire and steel, until a single banner remained standing.",
}

async def main():
    for key, text in LINES.items():
        path = os.path.join(OUT, f"{key}.mp3")
        await edge_tts.Communicate(text, VOICE, rate="-8%", pitch="-4Hz").save(path)
        print("OK:", path)

asyncio.run(main())