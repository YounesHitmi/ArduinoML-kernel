// Wiring code generated from an ArduinoML model
// Application name: airlock

long debounce = 200;

enum STATE {closed, opened, leftOpen, violation};
STATE currentState = closed;
unsigned long stateEntryTime = 0;

boolean door1BounceGuard = false;
long door1LastDebounceTime = 0;

boolean door2BounceGuard = false;
long door2LastDebounceTime = 0;

// Error states: the error LED blinks <code> times (250 ms on, 250 ms off), then stays off 1500 ms, and so on
void blinkErrorCode(int pin, unsigned long code) {
  unsigned long t = (millis() - stateEntryTime) % (code * 500 + 1500);
  digitalWrite(pin, (t < code * 500 && t % 500 < 250) ? HIGH : LOW);
}

void setup(){
  pinMode(8, INPUT);  // door1 [Sensor]
  pinMode(9, INPUT);  // door2 [Sensor]
  pinMode(11, OUTPUT); // openLed [Actuator]
  pinMode(12, OUTPUT); // redLed [Actuator]
  stateEntryTime = millis(); // entering the initial state
}

void loop() {
	switch(currentState){
		case closed:
			digitalWrite(11,LOW);
			door1BounceGuard = millis() - door1LastDebounceTime > debounce;
			door2BounceGuard = millis() - door2LastDebounceTime > debounce;
			if( (digitalRead(8) == HIGH && digitalRead(9) == HIGH) && door1BounceGuard && door2BounceGuard) {
				door1LastDebounceTime = millis();
				door2LastDebounceTime = millis();
				stateEntryTime = millis();
				currentState = violation;
				break;
			}
			door1BounceGuard = millis() - door1LastDebounceTime > debounce;
			door2BounceGuard = millis() - door2LastDebounceTime > debounce;
			if( (digitalRead(8) == HIGH || digitalRead(9) == HIGH) && door1BounceGuard && door2BounceGuard) {
				door1LastDebounceTime = millis();
				door2LastDebounceTime = millis();
				stateEntryTime = millis();
				currentState = opened;
				break;
			}
		break;
		case opened:
			digitalWrite(11,HIGH);
			door1BounceGuard = millis() - door1LastDebounceTime > debounce;
			door2BounceGuard = millis() - door2LastDebounceTime > debounce;
			if( (digitalRead(8) == HIGH && digitalRead(9) == HIGH) && door1BounceGuard && door2BounceGuard) {
				door1LastDebounceTime = millis();
				door2LastDebounceTime = millis();
				stateEntryTime = millis();
				currentState = violation;
				break;
			}
			door1BounceGuard = millis() - door1LastDebounceTime > debounce;
			door2BounceGuard = millis() - door2LastDebounceTime > debounce;
			if( (digitalRead(8) == LOW && digitalRead(9) == LOW) && door1BounceGuard && door2BounceGuard) {
				door1LastDebounceTime = millis();
				door2LastDebounceTime = millis();
				stateEntryTime = millis();
				currentState = closed;
				break;
			}
			if( millis() - stateEntryTime >= 10000 ) {
				stateEntryTime = millis();
				currentState = leftOpen;
				break;
			}
		break;
		case leftOpen:
			blinkErrorCode(12, 2); // error 2, signalled by redLed
			door1BounceGuard = millis() - door1LastDebounceTime > debounce;
			door2BounceGuard = millis() - door2LastDebounceTime > debounce;
			if( (digitalRead(8) == HIGH && digitalRead(9) == HIGH) && door1BounceGuard && door2BounceGuard) {
				door1LastDebounceTime = millis();
				door2LastDebounceTime = millis();
				digitalWrite(12,LOW); // leaving the error: redLed is switched off
				stateEntryTime = millis();
				currentState = violation;
				break;
			}
			door1BounceGuard = millis() - door1LastDebounceTime > debounce;
			door2BounceGuard = millis() - door2LastDebounceTime > debounce;
			if( (digitalRead(8) == LOW && digitalRead(9) == LOW) && door1BounceGuard && door2BounceGuard) {
				door1LastDebounceTime = millis();
				door2LastDebounceTime = millis();
				digitalWrite(12,LOW); // leaving the error: redLed is switched off
				stateEntryTime = millis();
				currentState = closed;
				break;
			}
		break;
		case violation:
			digitalWrite(11,LOW);
			blinkErrorCode(12, 3); // error 3, signalled by redLed
		break;
	}
}
