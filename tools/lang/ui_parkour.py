L={}
def _x(prefix,rows):
    for r in rows.strip().split('\n'):
        k,en,de=r.split('|'); L[prefix+k]=(en,de)
_x('lockout.parkour.','''
title|Parkour|Parcours
pad|Checkpoint %s|Checkpoint %s
finish|Finish|Ziel
stage.1|Stage 1: easy|Etappe 1: ganz leicht
stage.2|Stage 2: relaxed|Etappe 2: locker
stage.3|Stage 3: tricky|Etappe 3: knifflig
stage.4|Stage 4: hard|Etappe 4: schwer
stage.5|Stage 5: extreme|Etappe 5: extrem
ready|The clock starts with your first jump|Die Zeit läuft ab deinem ersten Sprung
resume|Sneak: go on at checkpoint %s. Jump: start again|Schleichen: weiter bei Checkpoint %s. Springen: von vorn
clock|Parkour  %s|Parcours  %s
checkpoint|Checkpoint %s after %s. Next: %s|Checkpoint %s nach %s. Als Nächstes: %s
done|%s finished the parkour in %s!|%s hat den Parcours in %s geschafft!
record|%s finished the parkour in %s. New record!|%s hat den Parcours in %s geschafft. Neuer Rekord!
best|%s. %s  %s|%s. %s  %s
''')
