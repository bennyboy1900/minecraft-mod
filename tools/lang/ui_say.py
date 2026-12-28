# The event in which everything somebody says goes away. The words for the blocks are in spoken_blocks.txt.
L={}
def x(p,rows):
    for r in rows.strip().split('\n'):
        k,a,b=[y.strip() for y in r.split('|')]
        L[p+k]=(a,b)
x('event.lockout.','''
say_gone|Everything you say goes away|Alles, was du sagst, ist weg
say_gone.desc|Say the name of a block and it is gone from everyone's chunk. Dirt, stone, water, anything. German or English.|Sag einen Block, und er verschwindet bei allen aus dem Chunk. Erde, Stein, Wasser, egal was. Deutsch oder Englisch.
''')
x('event.lockout.say_gone.','''
t0|???|???
d0|You'll need your microphone in a second. That's all you get to know.|Gleich brauchst du dein Mikrofon. Mehr verraten wir nicht.
go|Watch your mouth!|Pass auf, was du sagst!
miss|No %s in any chunk|%s gibt's in keinem Chunk
mute|You're without a microphone|Du bist ohne Mikrofon dabei
deaf|Speech recognition is missing|Spracherkennung fehlt
best|Talked away the most|Am meisten weggeredet
mic.title|Set up your microphone|Mikrofon einstellen
mic.secret|We won't tell you what for|Wofür, verraten wir noch nicht
mic.choose|Which one are you talking into?|In welches sprichst du?
mic.default|Default device|Standardgerät
mic.say|Say out loud: one, two, three|Sag laut: eins, zwei, drei
mic.again|I hear you! Say it once more|Ich hör dich! Sag's nochmal
mic.heard|Heard: %s|Verstanden: %s
mic.broken|This microphone won't start. Pick another one.|Das Mikrofon geht nicht an. Nimm ein anderes.
mic.first|Say something first|Erst was sagen
mic.ready|Works, ready!|Passt, bereit!
mic.pass|No microphone|Kein Mikrofon
mic.waiting|Ready. Waiting for the others: %s|Bereit. Warte noch auf: %s
mic.private|Your voice never leaves your PC|Deine Stimme bleibt auf deinem PC
mic.loading|Loading speech recognition: %s%%|Spracherkennung lädt: %s%%
mic.failed|Speech recognition didn't load. Click to try again.|Spracherkennung konnte nicht laden. Klick zum Wiederholen.
mic.all|Everyone's ready|Alle bereit
mic.soon|Here we go ...|Es geht los ...
''')
