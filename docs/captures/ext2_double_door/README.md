# Extension 2 — Levée d'exception : scénario de la double porte (Wokwi)

Simulation sur [Wokwi](https://wokwi.com) (Arduino Uno) du code généré
[`double_door.ino`](../../../scenarios/external/double_door/double_door.ino) (DSL externe) ; le code généré par le
DSL interne ([`DoubleDoor.ino`](../../../scenarios/internal/DoubleDoor/DoubleDoor.ino)) est identique, à l'en-tête près.

Pour rejouer : nouveau projet Arduino Uno sur Wokwi, coller le `.ino` dans `sketch.ino` et [`diagram.json`](diagram.json)
dans `diagram.json`, lancer ▶, cliquer sur le circuit puis utiliser le clavier : **A** = porte 1 (pin 8), **L** = porte 2 (pin 9).

| Capture | Action | Résultat attendu et observé |
|---|---|---|
| [1_idle.png](1_idle.png) | Aucune | État initial `closed` : les deux LED sont éteintes |
| [2_opened.png](2_opened.png) | A maintenu (une seule porte) | État `opened` : la LED verte « open » est allumée, la rouge éteinte ; relâcher la referme |
| [3_error.png](3_error.png) | A et L appuyés en même temps | État d'erreur `violation` (code 3) : la LED verte s'éteint, la LED rouge clignote 3 fois (250 ms), reste éteinte 1,5 s, et ainsi de suite ; appuyer de nouveau sur les boutons n'a plus aucun effet (état puits), seul un reset en sort |

La capture 3 est prise pendant une phase allumée du clignotement.

La simulation a été exécutée avec les deux `.ino` (DSL externe et DSL interne) : comportement identique.
