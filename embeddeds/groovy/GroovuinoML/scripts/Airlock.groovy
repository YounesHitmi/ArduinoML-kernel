// Recoverable errors: the double door of a secure airlock, where an incident is not always a disaster.
// Pushing one button opens its door (the open LED is switched on); releasing it closes the door.
// A door left open for more than 10 s is an incident: the system enters the recoverable error 2 (the red LED
// blinks 2 times, then stays off, and so on), and goes back to normal as soon as both doors are closed again.
// Opening both doors at the same time is a violation: the fatal error 3, left only by resetting the board.
// An incident that gets worse (the second door is opened while the first one is left open) is also a violation.

sensor "door1" pin 8
sensor "door2" pin 9
actuator "openLed" pin 11
actuator "redLed" pin 12 signals errors

state "closed" means openLed becomes low
state "opened" means openLed becomes high
// recoverable: it gets worse, or it is recovered (the red LED is then switched off)
recoverableError "leftOpen" code 2
// fatal: the system stays here until the board is reset
error "violation" code 3 means openLed becomes low

initial closed

// transitions are tested in their order: the violation first
from closed to violation when door1 becomes high and door2 becomes high
from closed to opened when door1 becomes high or door2 becomes high
from opened to violation when door1 becomes high and door2 becomes high
from opened to closed when door1 becomes low and door2 becomes low
from opened to leftOpen after 10.s
from leftOpen to violation when door1 becomes high and door2 becomes high
from leftOpen to closed when door1 becomes low and door2 becomes low

export "Airlock"
