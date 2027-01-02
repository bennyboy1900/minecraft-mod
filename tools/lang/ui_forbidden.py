# The event in which everybody has a word they must not say. The words themselves are in forbidden_words.txt.
L={}
def x(p,rows):
    for r in rows.strip().split('\n'):
        k,a,b=[y.strip() for y in r.split('|')]
        L[p+k]=(a,b)
x('event.lockout.','''
forbidden_word|Forbidden Word|Verbotenes Wort
forbidden_word.desc|Everyone has a secret word above their head, and only you can't see yours. Say it and lightning strikes. Get the others to talk!|Jeder hat ein geheimes Wort über dem Kopf, nur du siehst deins nicht. Sagst du es, trifft dich ein Blitz. Bring die anderen zum Reden!
''')
x('event.lockout.forbidden_word.','''
mic|So that we hear when you say your word|Damit wir hören, wenn du dein Wort sagst
go|Don't say your word!|Sag nicht dein Wort!
go.more|The others can see it above your head|Die anderen sehen es über deinem Kopf
list|Forbidden words|Verbotene Wörter
secret|You: ???|Du: ???
said|%s said "%s"|%s hat „%s“ gesagt
yours|Your word was|Dein Wort war
next|You already have a new one|Du hast schon ein neues
end|Struck by lightning|Vom Blitz getroffen
end.word|Last word|Letztes Wort
end.hits|Strikes|Blitze
''')
