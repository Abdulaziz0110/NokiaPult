package javax.microedition.lcdui; class MidletRes { static boolean missing(String n){ return !new java.io.File("res" + n).exists(); } }
