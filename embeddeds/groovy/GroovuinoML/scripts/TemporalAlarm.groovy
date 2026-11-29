// Pushing the button switches the LED on; it is switched off 800 ms later.
// The system then waits for a new push: holding the button does not switch the LED on again.

sensor "button" pin 8
actuator "led" pin 11

state "idle" means led becomes low
state "lit" means led becomes high
// the LED is off, waiting for the button to be released before accepting a new push
state "released" means led becomes low

initial idle

from idle to lit when button becomes high
from lit to released after 800.ms
from released to idle when button becomes low

export "TemporalAlarm"
