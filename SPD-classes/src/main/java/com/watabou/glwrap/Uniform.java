/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2026 Evan Debenham
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 */

package com.watabou.glwrap;

import com.badlogic.gdx.Gdx;

public class Uniform {

	private int location;
	
	public Uniform(int location) {
		this.location = location;
	}
	
	public int location() {
		return location;
	}
	
	public void enable() {
		Gdx.gl.glEnableVertexAttribArray(location);
	}
	
	public void disable() {
		Gdx.gl.glDisableVertexAttribArray(location);
	}
	
	//last values sent, uniforms keep their value in the program so repeats can be skipped
	private boolean set4f = false;
	private float c1, c2, c3, c4;

	public void value1f(float value) {
		set4f = false;
		Gdx.gl.glUniform1f(location, value);
	}
	
	public void value2f(float v1, float v2) {
		set4f = false;
		Gdx.gl.glUniform2f(location, v1, v2);
	}
	
	public void value4f(float v1, float v2, float v3, float v4) {
		if (set4f && v1 == c1 && v2 == c2 && v3 == c3 && v4 == c4){
			return;
		}
		set4f = true;
		c1 = v1; c2 = v2; c3 = v3; c4 = v4;
		Gdx.gl.glUniform4f(location, v1, v2, v3, v4);
	}
	
	public void valueM3(float[] value) {
		Gdx.gl.glUniformMatrix3fv(location, 1, false, value, 0);
	}
	
	public void valueM4(float[] value) {
		Gdx.gl.glUniformMatrix4fv(location, 1, false, value, 0);
	}
}