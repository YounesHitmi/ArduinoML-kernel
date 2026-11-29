// Wiring code generated from an ArduinoML model
// Application name: verySimpleAlarm

long debounce = 200;

enum STATE {idle, alarm};
STATE currentState = idle;

boolean buttonBounceGuard = false;
long buttonLastDebounceTime = 0;

void setup(){
  pinMode(8, INPUT);  // button [Sensor]
  pinMode(11, OUTPUT); // led [Actuator]
  pinMode(12, OUTPUT); // buzzer [Actuator]
}

void loop() {
	switch(currentState){
		case idle:
			digitalWrite(11,LOW);
			digitalWrite(12,LOW);
			buttonBounceGuard = millis() - buttonLastDebounceTime > debounce;
			if( digitalRead(8) == HIGH && buttonBounceGuard) {
				buttonLastDebounceTime = millis();
				currentState = alarm;
				break;
			}
		break;
		case alarm:
			digitalWrite(11,HIGH);
			digitalWrite(12,HIGH);
			buttonBounceGuard = millis() - buttonLastDebounceTime > debounce;
			if( digitalRead(8) == LOW && buttonBounceGuard) {
				buttonLastDebounceTime = millis();
				currentState = idle;
				break;
			}
		break;
	}
}
