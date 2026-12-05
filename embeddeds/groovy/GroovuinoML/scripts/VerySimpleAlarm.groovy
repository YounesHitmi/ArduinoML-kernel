// Pushing the button switches on the LED and the buzzer.
// Releasing the button switches them off.

// The push button settles in a few ms: a 50 ms debounce is enough (200 ms when omitted)
sensor "button" pin 8 debounce 60.ms
actuator "led" pin 11
actuator "buzzer" pin 12

state "idle" means led becomes low and buzzer becomes low
state "alarm" means led becomes high and buzzer becomes high

initial idle

from idle to alarm when button becomes high
from alarm to idle when button becomes low

export "VerySimpleAlarm"
