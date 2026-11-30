// Wiring code generated from an ArduinoML model
// Application name: xorLed

long debounce = 200;

enum STATE {ledOff, ledOn};
STATE currentState = ledOff;

boolean button1BounceGuard = false;
long button1LastDebounceTime = 0;

boolean button2BounceGuard = false;
long button2LastDebounceTime = 0;

void setup(){
  pinMode(8, INPUT);  // button1 [Sensor]
  pinMode(9, INPUT);  // button2 [Sensor]
  pinMode(12, OUTPUT); // led [Actuator]
}

void loop() {
	switch(currentState){
		case ledOff:
			digitalWrite(12,LOW);
			button1BounceGuard = millis() - button1LastDebounceTime > debounce;
			button2BounceGuard = millis() - button2LastDebounceTime > debounce;
			if( ((digitalRead(8) == HIGH && digitalRead(9) == LOW) || (digitalRead(8) == LOW && digitalRead(9) == HIGH)) && button1BounceGuard && button2BounceGuard) {
				button1LastDebounceTime = millis();
				button2LastDebounceTime = millis();
				currentState = ledOn;
				break;
			}
		break;
		case ledOn:
			digitalWrite(12,HIGH);
			button1BounceGuard = millis() - button1LastDebounceTime > debounce;
			button2BounceGuard = millis() - button2LastDebounceTime > debounce;
			if( ((digitalRead(8) == HIGH && digitalRead(9) == HIGH) || (digitalRead(8) == LOW && digitalRead(9) == LOW)) && button1BounceGuard && button2BounceGuard) {
				button1LastDebounceTime = millis();
				button2LastDebounceTime = millis();
				currentState = ledOff;
				break;
			}
		break;
	}
}
