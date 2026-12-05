// Pushing the button once switches the LED on. Pushing it again switches it off, and so on.
//
// A push is a press followed by a release: after each press, the system waits for the button to be
// released before accepting the next push. Otherwise, holding the button would switch the LED
// on and off again every 200 ms (the debounce delay), as long as the button is held.

sensor "button" pin 8
actuator "led" pin 11

state "off" means led becomes low
// the LED is on, waiting for the button to be released
state "turningOn" means led becomes high
state "on" means led becomes high
// the LED is off, waiting for the button to be released
state "turningOff" means led becomes low

initial off

from off to turningOn when button becomes high
from turningOn to on when button becomes low
from on to turningOff when button becomes high
from turningOff to off when button becomes low

export "StateBasedAlarm"
