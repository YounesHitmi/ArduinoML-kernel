// Scenario 2 with 'not': the buzzer sounds if and only if both buttons are pushed at the same time.
// The alarm stops as soon as the condition that started it no longer holds.
//
// Compare with DualCheckAlarm.groovy, which writes the same negation by hand (De Morgan):
// 'button1 becomes low or button2 becomes low'.

sensor "button1" pin 8
sensor "button2" pin 9
actuator "buzzer" pin 12

state "idle" means buzzer becomes low
state "alarm" means buzzer becomes high

initial idle

from idle to alarm when button1 becomes high and button2 becomes high
from alarm to idle when not(allOf(button1: high, button2: high))

export "DualCheckAlarmNot"
