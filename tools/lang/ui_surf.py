L={}
def _x(prefix,rows):
    for r in rows.strip().split('\n'):
        k,en,de=r.split('|'); L[prefix+k]=(en,de)
_x('event.lockout.','''
shield_surf|Shield Surfing|Schildsurfen
shield_surf.desc|Jump and sneak in the air to surf on your shield. Downhill you get faster and faster, and with enough speed you even skim over lava. The shield is yours to keep.|Spring und schleich in der Luft, dann surfst du auf deinem Schild. Bergab wirst du immer schneller, und mit genug Schwung kommst du sogar über Lava. Den Schild darfst du behalten.
shield_surf.use|Jump, then sneak in the air!|Springen, dann in der Luft schleichen!
shield_surf.lore0|Surf: jump, then sneak in the air|Surfen: springen, dann in der Luft schleichen
shield_surf.lore1|Forward to push off, jump to hop, sneak to get off|Vorwärts holt Schwung, Springen hüpft, Schleichen steigt ab
all_fours|On All Fours|Auf allen vieren
all_fours.desc|Everyone crawls and is only one block high, mobs too. You fit through every gap, and a tunnel only has to be one block high.|Alle krabbeln und sind nur einen Block hoch, auch die Mobs. Du passt durch jede Lücke, und Tunnel musst du nur einen Block hoch graben.
''')
_x('lockout.events.power.','''
surf|Surf in the air|In der Luft: surfen
surf_off|Get off|Absteigen
''')
