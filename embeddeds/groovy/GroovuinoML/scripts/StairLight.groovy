// Temporal action (blinks): a push switches the stair light on for 10 s. The light then blinks for 3 s to warn that
// it is about to switch off, and goes off. A push while the light is on, or during the warning, restarts the 10 s.
// The blinking does not disturb the timer of the state: 'after 3.s' still counts from the entry in 'warning'.

sensor "button" pin 8
actuator "light" pin 11

state "off" means light becomes low
state "on" means light becomes high
state "warning" means light blinks 250.ms

initial off

from off to on when button becomes pressed
from on to on when button becomes pressed
from on to warning after 10.s
from warning to on when button becomes pressed
from warning to off after 3.s

export "StairLight"
