// The buzzer sounds if and only if both buttons are pushed at the same time.
// Releasing at least one of the buttons stops the sound.

sensor "button1" pin 8
sensor "button2" pin 9
actuator "buzzer" pin 12

state "idle" means buzzer becomes low
state "alarm" means buzzer becomes high

initial idle

from idle to alarm when button1 becomes high and button2 becomes high
from alarm to idle when button1 becomes low or button2 becomes low

export "DualCheckAlarm"
