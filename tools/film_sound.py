"""Puts the sound of a filmed trailer together: python3 tools/film_sound.py <folder of the pictures> <out.wav>

The console command "record" writes down which sound starts when, how loud, and where the camera is. Here the same sounds are
mixed the way the game does it: linear distance, left and right, and everything steps back while Rainer speaks."""
import pathlib
import subprocess
import sys

import numpy as np

RATE = 48000
TICK = RATE // 20


def load(path, pitch):
	"""Stereo stays stereo, everything else comes back as one channel."""
	channels = int(subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'stream=channels', '-of', 'csv=p=0', path], capture_output=True, text=True).stdout.split()[0])
	rate = int(subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'stream=sample_rate', '-of', 'csv=p=0', path], capture_output=True, text=True).stdout.split()[0])
	raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-af', f'asetrate={round(rate * pitch)},aresample={RATE}', '-f', 'f32le', '-'], capture_output=True).stdout
	return np.frombuffer(raw, '<f4').reshape(-1, channels)


def main(folder, out):
	folder = pathlib.Path(folder) / 'sound'
	ears, plays, loops = {}, [], {}
	for line in (folder / 'list.txt').read_text().splitlines():
		kind, *rest = line.split()
		if kind == 'ear':
			ears[int(rest[0])] = np.array([float(v) for v in rest[1:]])
		elif kind == 'loop':
			loops.setdefault((rest[1], rest[2]), {})[int(rest[0])] = [float(v) for v in rest[3:]]
		else:
			# What the list calls tick 5 is heard at the end of it.
			plays.append([int(rest[0]) + 1, *rest[1:]])
	total = (max(ears) + 1) * TICK
	mix = np.zeros((total, 2), np.float32)
	ready = {}

	def sound(name, pitch):
		if (name, pitch) not in ready:
			ready[name, pitch] = load(str(folder / name), pitch)
		return ready[name, pitch]

	# While somebody speaks, the audience and the jingles go down to half.
	speech = np.zeros(max(ears) + 2)
	for tick, event, name, volume, pitch, *_ in plays:
		if 'voice.' in event:
			speech[int(tick):int(tick) + len(sound(name, float(pitch))) // TICK + 1] = 1
	duck, level = [], 1.0
	for s in speech:
		goal = 0.5 if s else 1.0
		level = min(goal, level + 0.05) if goal > level else max(goal, level - 0.05)
		duck.append(level)
	duck = np.interp(np.arange(total) / TICK, np.arange(len(duck)), duck).astype(np.float32)

	for tick, event, name, volume, pitch, reach, x, y, z in plays:
		data, start, reach = sound(name, float(pitch)), int(tick) * TICK, float(reach)
		data = data[:total - start]
		if not len(data):
			continue
		if data.shape[1] == 1:
			left = right = 1.0
			if reach:
				ex, ey, ez, yaw = ears[min(int(tick), max(ears))]
				way = np.array([float(x) - ex, float(y) - ey, float(z) - ez])
				far = np.linalg.norm(way)
				gain = max(0.0, 1 - far / reach)
				a = np.radians(yaw)
				# Minecraft looks along (-sin, cos), so its right hand points to (-cos, -sin).
				side = (way[0] * -np.cos(a) + way[2] * -np.sin(a)) / max(far, 1) * 0.7
				left, right = gain * np.sqrt(1 - side), gain * np.sqrt(1 + side)
			data = np.concatenate([data * left, data * right], axis=1)
		data = data * np.float32(volume)
		if 'quiz.crowd' in event:
			data = data * duck[start:start + len(data), None]
		mix[start:start + len(data)] += data.astype(np.float32)
	# What goes round and round changes its pitch and loudness from tick to tick.
	for (_, name), steps in loops.items():
		data = sound(name, 1.0).mean(axis=1)
		at, before = 0.0, (0.0, 0.0)
		for tick in sorted(steps):
			volume, pitch, reach, x, y, z = steps[tick]
			ex, ey, ez, yaw = ears[min(tick, max(ears))]
			way = np.array([x - ex, y - ey, z - ez])
			far = np.linalg.norm(way)
			a = np.radians(yaw)
			side = (way[0] * -np.cos(a) + way[2] * -np.sin(a)) / max(far, 1) * 0.7
			gain = volume * max(0.0, 1 - far / reach)
			now = (gain * np.sqrt(1 - side), gain * np.sqrt(1 + side))
			index = (at + np.arange(TICK) * pitch) % len(data)
			low = index.astype(int)
			part = data[low] * (1 - index % 1) + data[(low + 1) % len(data)] * (index % 1)
			start = tick * TICK
			for c in (0, 1):
				mix[start:start + TICK, c] += (part * np.linspace(before[c], now[c], TICK))[:max(0, total - start)]
			at, before = at + TICK * pitch, now
	fade = min(total, RATE // 2)
	mix[-fade:] *= np.linspace(1, 0, fade, dtype=np.float32)[:, None]
	mix /= max(1.0, float(np.abs(mix).max()))
	subprocess.run(['ffmpeg', '-y', '-v', 'error', '-f', 'f32le', '-ar', str(RATE), '-ac', '2', '-i', '-', out], input=mix.tobytes(), check=True)
	print(len(plays), 'sounds,', total / RATE, 'seconds, peak', float(np.abs(mix).max()))


main(*sys.argv[1:])
