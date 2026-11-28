// XOR: the LED is on if and only if exactly one of the two buttons is pushed.
// Pushing both buttons, or none of them, switches the LED off.

sensor "button1" pin 8
sensor "button2" pin 9
actuator "led" pin 12

state "ledOff" means led becomes low
state "ledOn" means led becomes high

initial ledOff

// 'and' binds tighter than 'or': (b1 high and b2 low) or (b1 low and b2 high)
from ledOff to ledOn when button1 becomes high and button2 becomes low or button1 becomes low and button2 becomes high
// same thing written with explicit groups
from ledOn to ledOff when allOf(button1: high, button2: high) or allOf(button1: low, button2: low)

export "Xor"
