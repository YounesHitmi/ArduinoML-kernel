// Pushing the button switches on the LED and the buzzer.
// Releasing the button switches them off.

sensor "button" pin 8
actuator "led" pin 11
actuator "buzzer" pin 12

state "idle" means led becomes low and buzzer becomes low
state "alarm" means led becomes high and buzzer becomes high

initial idle

from idle to alarm when button becomes high
from alarm to idle when button becomes low

export "VerySimpleAlarm"
