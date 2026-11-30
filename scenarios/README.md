# Scénarios d'acceptation

Code Arduino (`.ino`) généré pour chaque scénario, avec les deux DSL.
Chaque `.ino` est rangé dans un dossier du même nom, comme l'exige l'IDE Arduino.

| # | Scénario | Source externe (ANTLR) | Source interne (Groovy) | Code généré |
|---|---|---|---|---|
| 1 | Alarme très simple : appuyer sur le bouton allume la LED et le buzzer, le relâcher les éteint | [`very_simple_alarm.arduinoml`](../externals/antlr/src/main/resources/very_simple_alarm.arduinoml) | [`VerySimpleAlarm.groovy`](../embeddeds/groovy/GroovuinoML/scripts/VerySimpleAlarm.groovy) | [externe](external/very_simple_alarm/very_simple_alarm.ino) · [interne](internal/VerySimpleAlarm/VerySimpleAlarm.ino) |
| 2 | Alarme à double vérification : le buzzer sonne si et seulement si les deux boutons sont pressés ; relâcher au moins un bouton coupe le son | [`dual_check_alarm.arduinoml`](../externals/antlr/src/main/resources/dual_check_alarm.arduinoml) | [`DualCheckAlarm.groovy`](../embeddeds/groovy/GroovuinoML/scripts/DualCheckAlarm.groovy) | [externe](external/dual_check_alarm/dual_check_alarm.ino) · [interne](internal/DualCheckAlarm/DualCheckAlarm.ino) |
| Ext. 1 | Transitions temporelles : appuyer sur le bouton allume la LED, qui s'éteint 800 ms plus tard ; le système attend ensuite un nouvel appui (garder le bouton enfoncé ne la rallume pas) | [`temporal_alarm.arduinoml`](../externals/antlr/src/main/resources/temporal_alarm.arduinoml) | [`TemporalAlarm.groovy`](../embeddeds/groovy/GroovuinoML/scripts/TemporalAlarm.groovy) | [externe](external/temporal_alarm/temporal_alarm.ino) · [interne](internal/TemporalAlarm/TemporalAlarm.ino) |
| Ext. 2 | Levée d'exception (double porte) : les deux boutons doivent être utilisés exclusivement ; un appui ouvre sa porte (LED allumée), relâcher la referme ; appuyer sur les deux en même temps bloque le système dans l'erreur 3, où la LED rouge clignote 3 fois, s'éteint, et ainsi de suite | [`double_door.arduinoml`](../externals/antlr/src/main/resources/double_door.arduinoml) | [`DoubleDoor.groovy`](../embeddeds/groovy/GroovuinoML/scripts/DoubleDoor.groovy) | [externe](external/double_door/double_door.ino) · [interne](internal/DoubleDoor/DoubleDoor.ino) |

## Câblage

| Scénario | Capteurs | Actionneurs |
|---|---|---|
| 1 | bouton : pin 8 | LED : pin 11 · buzzer : pin 12 |
| 2 | bouton 1 : pin 8 · bouton 2 : pin 9 | buzzer : pin 12 |
| Ext. 1 | bouton : pin 8 | LED : pin 11 |
| Ext. 2 | porte 1 : pin 8 · porte 2 : pin 9 | LED « porte ouverte » : pin 11 · LED rouge d'erreur : pin 12 |

Chaque bouton est branché entre sa pin et le 5V, avec une résistance de pull-down (10 kΩ) vers GND : relâché = `LOW`, appuyé = `HIGH`.

## Générer les `.ino`

```bash
scenarios/generate.sh                      # génère tous les programmes trouvés (DSL déjà compilés)
scenarios/generate.sh --build              # compile d'abord le noyau et les deux DSL
scenarios/generate.sh mon_prog.arduinoml MonScript.groovy   # seulement ces fichiers (n'importe où)
```

Sans fichier en argument, le script génère **tous** les programmes des deux DSL, sans liste à tenir à jour :
- `externals/antlr/src/main/resources/*.arduinoml` → `scenarios/external/<nom>/<nom>.ino`
- `embeddeds/groovy/GroovuinoML/scripts/*.groovy` → `scenarios/internal/<nom>/<nom>.ino`

Pour ajouter un scénario, il suffit donc de déposer son fichier source dans l'un de ces dossiers.

Le DSL est choisi d'après l'extension du fichier. Un programme qui ne compile pas est signalé avec la raison de l'erreur, et aucun `.ino` n'est écrit pour lui ; les autres sont quand même générés. Le script se termine avec le code 1 si au moins un programme a échoué. C'est normalement le cas de `syntax_error.arduinoml`, qui contient une erreur volontaire.

Les deux DSL produisent le même code ; seul le nom de l'application, dans le commentaire d'en-tête, diffère.
