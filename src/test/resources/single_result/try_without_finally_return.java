void x() {
    try {
        return;
    } catch (RuntimeException e) {
    }
    a = 1;
}
/* expected:
1    START  -> 3
3    RETURN -> end
*/