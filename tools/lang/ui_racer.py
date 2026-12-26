L={}
def _x(prefix,rows):
    for r in rows.strip().split('\n'):
        k,en,de=r.split('|'); L[prefix+k]=(en,de)
_x('event.lockout.','''
sports_cars|Sports Cars|Sportwagen
sports_cars.desc|Everyone gets a sports car: Porsche 911 GT3, Lamborghini Aventador, Ferrari F40, Nissan Skyline GT-R or Bugatti Chiron. Drifting fills the nitro and brings points. From 4000 points on there is a reward.|Alle bekommen einen Sportwagen: Porsche 911 GT3, Lamborghini Aventador, Ferrari F40, Nissan Skyline GT-R oder Bugatti Chiron. Driften füllt das Nitro und bringt Punkte. Ab 4000 Punkten gibt es eine Belohnung.
sports_cars.enter|Your car is here. Right-click to get in!|Dein Wagen ist da. Rechtsklick zum Einsteigen!
sports_cars.ends|The cars leave in five seconds. Brake!|In fünf Sekunden sind die Autos weg. Brems lieber!
sports_cars.best|Drift king: %s with %s points|Drift-König: %s mit %s Punkten
''')
_x('lockout.events.hint.','''
racer_drift|Handbrake, drift|Handbremse, driften
racer_launch|Standing: launch|Im Stand: Launch-Start
racer_nitro|Hold: nitro|Halten: Nitro
racer_next|Next car|Nächstes Auto
''')
_x('lockout.racer.','''
drift|Drift %s|Drift %s
gt3|Porsche 911 GT3|Porsche 911 GT3
aventador|Lamborghini Aventador|Lamborghini Aventador
f40|Ferrari F40|Ferrari F40
skyline|Nissan Skyline GT-R|Nissan Skyline GT-R
chiron|Bugatti Chiron|Bugatti Chiron
''')
_x('','''
item.lockout.racer|Sports Car|Sportwagen
entity.lockout.racer|Sports Car|Sportwagen
''')
