// Temporal transitions: the LED is switched on for 500 ms, then off for 1 s, and so on.
// No sensor: each state is left after a given time spent in it.

actuator "led" pin 12

state "lightOn" means led becomes high
state "lightOff" means led becomes low

initial lightOn

from lightOn to lightOff after 500.ms
from lightOff to lightOn after 1.s

export "Blink"
