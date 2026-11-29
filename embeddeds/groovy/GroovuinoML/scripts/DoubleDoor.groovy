// Exception throwing: a double-door entrance whose two buttons must be used exclusively.
// Pushing one button opens its door (the open LED is switched on); releasing it closes the door.
// Pushing both buttons at the very same time violates the double door: the system is blocked in error 3,
// where the red LED blinks 3 times, then stays off, and so on.

sensor "door1" pin 8
sensor "door2" pin 9
actuator "openLed" pin 11
actuator "redLed" pin 12 signals errors

state "closed" means openLed becomes low
state "opened" means openLed becomes high
// a sink: the system stays here until the board is reset
error "violation" code 3 means openLed becomes low

initial closed

// transitions are tested in their order: the violation first
from closed to violation when door1 becomes high and door2 becomes high
from closed to opened when door1 becomes high or door2 becomes high
from opened to violation when door1 becomes high and door2 becomes high
from opened to closed when door1 becomes low and door2 becomes low

export "DoubleDoor"
