grammar Arduinoml;


/******************
 ** Parser rules **
 ******************/

root            :   declaration bricks states EOF;

declaration     :   'application' name=IDENTIFIER;

bricks          :   (sensor|actuator)+;
    sensor      :   'sensor'   location ;
    actuator    :   'actuator' location ;
    location    :   id=IDENTIFIER ':' port=PORT_NUMBER;

states          :   state+;
    // A state may have no action (outputs are kept) or no transition (a final state, reported by the validator).
    state       :   initial? name=IDENTIFIER '{'  action* transition* '}';
    action      :   receiver=IDENTIFIER '<=' value=SIGNAL;
    transition  :   condition '=>' next=IDENTIFIER ;
    // Alternatives are listed by decreasing precedence: 'and' binds tighter than 'or'.
    condition   :   '(' condition ')'                               # parenthesizedCondition
                |   left=condition operator='and' right=condition   # andCondition
                |   left=condition operator='or'  right=condition   # orCondition
                |   trigger=IDENTIFIER 'is' value=SIGNAL            # sensorCondition
                ;
    initial     :   '->';

/*****************
 ** Lexer rules **
 *****************/

// Any number is accepted here: the model validator checks that the pin exists on the board,
// which gives a clearer message than a lexer error.
PORT_NUMBER     :   DIGIT+;
// Identifiers start with a lowercase letter, so that they never clash with HIGH / LOW.
IDENTIFIER      :   LOWERCASE (LOWERCASE|UPPERCASE|DIGIT|'_')*;
SIGNAL          :   'HIGH' | 'LOW';

/*************
 ** Helpers **
 *************/

fragment LOWERCASE  : [a-z];                                 // abstract rule, does not really exists
fragment UPPERCASE  : [A-Z];
fragment DIGIT      : [0-9];
NEWLINE             : ('\r'? '\n' | '\r')+      -> skip;
WS                  : ((' ' | '\t')+)           -> skip;     // who cares about whitespaces?
COMMENT             : '#' ~( '\r' | '\n' )*     -> skip;     // Single line comments, starting with a #
