package com.infusory.modelviewer

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import com.google.android.filament.EntityManager
import org.json.JSONObject
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private data class NodeLabel(val text:String,val x:Float,val y:Float,val z:Float)
private data class ScreenLabel(val text:String,val x:Float,val y:Float)
private data class ModelCard(val name:String, val asset:FilamentAsset, val anchors:List<NodeLabel>, var x:Float, var y:Float, var size:Float, var angle:Float=0f, var tilt:Float=0f, var zoom:Float=1f, var interactive:Boolean=false, var labels:Boolean=false, var screenLabels:List<ScreenLabel> = emptyList())

class MainActivity:Activity() {
    companion object { init { Utils.init() }; private const val TAG="ModelViewer" }
    private lateinit var host:FilamentHost
    private lateinit var overlay:CardOverlay
    private val names=listOf("Bulb","Fiagena","Lungs","Microscope","solarsystem")
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val root=FrameLayout(this).apply { setBackgroundColor(Color.rgb(242,246,250)) }
        host=FilamentHost(); root.addView(host,FrameLayout.LayoutParams(-1,-1))
        overlay=CardOverlay(); root.addView(overlay,FrameLayout.LayoutParams(-1,-1))
        val add=TextView(this).apply {
            text="+  Add model"; textSize=16f; setTextColor(Color.WHITE); setPadding(26,16,26,16); setBackgroundColor(Color.rgb(42,92,210))
            setOnClickListener { AlertDialog.Builder(this@MainActivity).setTitle("Choose a model").setItems(names.toTypedArray()) { _,i ->
                try { addChosenModel(names[i]) }
                catch(t:Throwable) { Log.e(TAG,"Failed loading ${names[i]}.glb",t); Toast.makeText(this@MainActivity,"Could not load ${names[i]}: ${t.message}",Toast.LENGTH_LONG).show() }
            }.show() }
        }
        root.addView(add,FrameLayout.LayoutParams(-2,-2,android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL).apply { topMargin=24 })
        setContentView(root)
    }
    private fun addChosenModel(name:String) {
        val cardOverlay=this.overlay
        val card=host.addModel(name,cardOverlay.cards.size)
        cardOverlay.cards.add(card)
        cardOverlay.postInvalidateOnAnimation()
    }
    override fun onResume(){ super.onResume(); if(::host.isInitialized) host.resume() }
    override fun onPause(){ if(::host.isInitialized) host.pause(); super.onPause() }
    override fun onDestroy(){ if(::host.isInitialized) host.destroy(); super.onDestroy() }

    private inner class CardOverlay:View(this@MainActivity) {
        val cards= mutableListOf<ModelCard>()
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        private var active:ModelCard?=null; private var px=0f; private var py=0f; private var pinch=0f
        override fun onDraw(c:Canvas) {
            super.onDraw(c)
            cards.forEach { card ->
                val l=card.x*width; val t=card.y*height; val s=card.size*min(width,height)
                p.color=0xaa77aaff.toInt(); p.style=Paint.Style.STROKE; p.strokeWidth=2f; c.drawRoundRect(l,t,l+s,t+s,16f,16f,p)
                p.style=Paint.Style.FILL; p.color=Color.WHITE; p.textSize=14f; c.drawText(card.name,l+9,t+22,p)
                listOf(if(card.interactive) "ROT" else "MOVE","Aa","×").forEachIndexed { i,label ->
                    val bx=l+s-37f-i*38f; p.color=if(i==0&&card.interactive) 0xff356ad2.toInt() else 0xdd202b3d.toInt()
                    c.drawRoundRect(bx,t+6,bx+32,t+35,7f,7f,p); p.color=Color.WHITE; p.textSize=if(i==0) 9f else 15f
                    c.drawText(label,bx+(32f-p.measureText(label))*.5f,t+25,p)
                }
                if(card.labels) card.screenLabels.forEach { label ->
                    val lx=(label.x+10f).coerceAtMost(l+s-110f); val ly=(label.y-10f).coerceAtLeast(t+48f)
                    p.color=0xffb8c9e6.toInt(); p.strokeWidth=1.5f; c.drawLine(label.x,label.y,lx,ly,p)
                    p.color=Color.WHITE; p.textSize=11f; c.drawText(label.text,lx+3f,ly-2f,p)
                }
            }
        }
        override fun onTouchEvent(e:MotionEvent):Boolean {
            when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    px=e.x; py=e.y
                    active=cards.asReversed().firstOrNull { e.x>=it.x*width && e.x<=it.x*width+it.size*min(width,height) && e.y>=it.y*height && e.y<=it.y*height+it.size*min(width,height) }
                    active?.let { card -> val right=card.x*width+card.size*min(width,height); val dx=e.x-right
                        if(e.y<card.y*height+44 && dx in -40f..0f) { card.interactive=!card.interactive; host.updateCard(card); active=null; invalidate() }
                        else if(e.y<card.y*height+44 && dx in -80f..-42f) { card.labels=!card.labels; host.updateCard(card); active=null; invalidate() }
                        else if(e.y<card.y*height+44 && dx in -120f..-82f) { host.removeModel(card); cards.remove(card); active=null; invalidate() }
                    }; return true
                }
                MotionEvent.ACTION_POINTER_DOWN -> { if(e.pointerCount>1) pinch=distance(e); return true }
                MotionEvent.ACTION_MOVE -> active?.let { card ->
                    if(e.pointerCount>1) { val d=distance(e); if(pinch>0f) { val delta=(d-pinch)/min(width,height); if(card.interactive) card.zoom=(card.zoom*(1+delta)).coerceIn(.25f,4f) else card.size=(card.size+delta).coerceIn(.16f,.7f) }; pinch=d }
                    else { val dx=(e.x-px)/width; val dy=(e.y-py)/height; if(card.interactive) { card.angle+=dx*4f; card.tilt+=dy*4f } else { card.x=(card.x+dx).coerceIn(0f,.85f); card.y=(card.y+dy).coerceIn(0f,.85f) }; px=e.x; py=e.y }
                    host.updateCard(card); invalidate()
                }
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> { active=null; pinch=0f; return true }
            }; return true
        }
        private fun distance(e:MotionEvent):Float { val dx=e.getX(0)-e.getX(1); val dy=e.getY(0)-e.getY(1); return kotlin.math.sqrt(dx*dx+dy*dy) }
    }

    private inner class FilamentHost:FrameLayout(this@MainActivity),UiHelper.RendererCallback,Choreographer.FrameCallback {
        private val surface=SurfaceView(this@MainActivity)
        private val ui=UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
        private val engine=Engine.create()
        private val renderer=engine.createRenderer()
        private val scene=engine.createScene()
        private val cameraEntity=EntityManager.get().create()
        private val camera=engine.createCamera(cameraEntity)
        private val view=engine.createView()
        private val materials=UbershaderProvider(engine)
        private val assetLoader=AssetLoader(engine,materials,EntityManager.get())
        private val resourceLoader=ResourceLoader(engine,false)
        private val cards= mutableListOf<ModelCard>()
        private var swap:SwapChain?=null; private var ready=false; private var dead=false; private var w=1; private var h=1
        init {
            addView(surface,LayoutParams(-1,-1)); view.scene=scene; view.camera=camera
            renderer.clearOptions=renderer.clearOptions.apply { clear=true; clearColor=floatArrayOf(.94f,.96f,.98f,1f) }
            camera.lookAt(0.0,0.0,8.0,0.0,0.0,0.0,0.0,1.0,0.0)
            val light=EntityManager.get().create()
            LightManager.Builder(LightManager.Type.SUN).color(1f,1f,1f).intensity(100_000f).direction(0f,-1f,-1f).build(engine,light); scene.addEntity(light)
            ui.renderCallback=this; ui.attachTo(surface)
        }
        fun addModel(name:String,index:Int):ModelCard {
            val bytes=assets.open("models/$name.glb").use { it.readBytes() }
            val anchors=readNodeLabels(bytes)
            val asset=assetLoader.createAsset(ByteBuffer.wrap(bytes)) ?: error("Filament rejected $name.glb")
            resourceLoader.asyncBeginLoad(asset); asset.releaseSourceData(); scene.addEntities(asset.entities)
            val card=ModelCard(name,asset,anchors,.1f+(index%3)*.25f,.2f+(index%2)*.3f,.28f)
            cards.add(card); updateCard(card)
            Log.i(TAG,"Filament loaded $name with ${asset.entities.size} entities, ${asset.resourceUris.size} resources")
            Log.i(TAG,"Read ${anchors.size} extras.prop anchors from $name")
            return card
        }
        fun updateCard(card:ModelCard) {
            val box=card.asset.boundingBox; val center=box.center; val half=box.halfExtent
            val extent=max(half[0],max(half[1],half[2])).coerceAtLeast(.0001f)
            val scale=(card.size*min(w,h)/h)/extent*card.zoom
            val a=card.angle; val tilt=card.tilt; val cs=cos(a); val sn=sin(a); val ct=cos(tilt); val st=sin(tilt)
            val cx=((card.x* w+card.size*min(w,h)*.5f)/w*2f-1f)* (w.toFloat()/h)
            val cy=1f-(card.y*h+card.size*min(w,h)*.5f)/h*2f
            val rx=cs*center[0]+sn*st*center[1]+sn*ct*center[2]
            val ry=ct*center[1]-st*center[2]
            val rz=-sn*center[0]+cs*st*center[1]+cs*ct*center[2]
            val tx=cx-scale*rx; val ty=cy-scale*ry; val tz=-scale*rz
            val m=floatArrayOf(scale*cs,0f,-scale*sn,0f, scale*sn*st,scale*ct,scale*cs*st,0f, scale*sn*ct,-scale*st,scale*cs*ct,0f, tx,ty,tz,1f)
            engine.transformManager.setTransform(engine.transformManager.getInstance(card.asset.root),m)
            val modelScale=card.size*min(w,h)/h*card.zoom
            card.screenLabels=if(!card.labels) emptyList() else card.anchors.mapNotNull { anchor ->
                val nx=(anchor.x-center[0])/extent; val ny=(anchor.y-center[1])/extent; val nz=(anchor.z-center[2])/extent
                val rotatedX=cs*nx+sn*st*ny+sn*ct*nz; val rotatedY=ct*ny-st*nz
                val worldX=cx+modelScale*rotatedX; val worldY=cy+modelScale*rotatedY
                val screenX=(worldX/(w.toFloat()/h)+1f)*.5f*w; val screenY=(1f-worldY)*.5f*h
                if(screenX.isFinite()&&screenY.isFinite()) ScreenLabel(anchor.text,screenX,screenY) else null
            }
        }
        private fun readNodeLabels(bytes:ByteArray):List<NodeLabel> {
            val header=ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN); require(header.capacity()>=20) { "GLB is truncated" }
            header.position(12); val jsonLength=header.int; header.int
            require(jsonLength>0&&20L+jsonLength<=bytes.size) { "GLB JSON chunk is invalid" }
            val json=JSONObject(String(bytes,20,jsonLength,Charsets.UTF_8).trimEnd('\u0000',' '))
            val nodes=json.optJSONArray("nodes")?:return emptyList(); val result=mutableListOf<NodeLabel>()
            val parents=IntArray(nodes.length()) { -1 }
            for(i in 0 until nodes.length()) nodes.optJSONObject(i)?.optJSONArray("children")?.let { children ->
                for(j in 0 until children.length()) { val child=children.optInt(j,-1); if(child in parents.indices) parents[child]=i }
            }
            val world=Array<FloatArray?>(nodes.length()) { null }
            fun worldMatrix(index:Int,depth:Int=0):FloatArray {
                world[index]?.let{return it}; require(depth<nodes.length()+1) { "node hierarchy cycle" }
                val node=nodes.getJSONObject(index); val local=localNodeMatrix(node); val parent=parents[index]
                val resultMatrix=if(parent>=0) multiply(worldMatrix(parent,depth+1),local) else local
                world[index]=resultMatrix; return resultMatrix
            }
            for(i in 0 until nodes.length()) {
                val node=nodes.optJSONObject(i)?:continue
                val label=node.optJSONObject("extras")?.optString("prop")?.takeIf { it.isNotBlank() }?:continue
                val m=worldMatrix(i)
                result.add(NodeLabel(label,m[12],m[13],m[14]))
            }
            return result
        }
        private fun localNodeMatrix(node:JSONObject):FloatArray {
            val matrix=node.optJSONArray("matrix")
            if(matrix!=null&&matrix.length()==16) return FloatArray(16){matrix.optDouble(it,if(it%5==0) 1.0 else 0.0).toFloat()}
            val t=node.optJSONArray("translation"); val r=node.optJSONArray("rotation"); val s=node.optJSONArray("scale")
            val x=r?.optDouble(0,0.0)?.toFloat()?:0f; val y=r?.optDouble(1,0.0)?.toFloat()?:0f; val z=r?.optDouble(2,0.0)?.toFloat()?:0f; val w=r?.optDouble(3,1.0)?.toFloat()?:1f
            val sx=s?.optDouble(0,1.0)?.toFloat()?:1f; val sy=s?.optDouble(1,1.0)?.toFloat()?:1f; val sz=s?.optDouble(2,1.0)?.toFloat()?:1f
            val tx=t?.optDouble(0,0.0)?.toFloat()?:0f; val ty=t?.optDouble(1,0.0)?.toFloat()?:0f; val tz=t?.optDouble(2,0.0)?.toFloat()?:0f
            return floatArrayOf((1-2*y*y-2*z*z)*sx,2*(x*y+z*w)*sx,2*(x*z-y*w)*sx,0f, 2*(x*y-z*w)*sy,(1-2*x*x-2*z*z)*sy,2*(y*z+x*w)*sy,0f, 2*(x*z+y*w)*sz,2*(y*z-x*w)*sz,(1-2*x*x-2*y*y)*sz,0f, tx,ty,tz,1f)
        }
        private fun multiply(a:FloatArray,b:FloatArray):FloatArray {
            val out=FloatArray(16)
            for(col in 0..3) for(row in 0..3) { var value=0f; for(k in 0..3) value+=a[k*4+row]*b[col*4+k]; out[col*4+row]=value }
            return out
        }
        fun removeModel(card:ModelCard) { scene.removeEntities(card.asset.entities); assetLoader.destroyAsset(card.asset); cards.remove(card); Log.i(TAG,"Released ${card.name}") }
        override fun onNativeWindowChanged(surface:Surface) { swap?.let { engine.destroySwapChain(it) }; swap=engine.createSwapChain(surface); ready=true; Choreographer.getInstance().postFrameCallback(this) }
        override fun onDetachedFromSurface() { ready=false; swap?.let { engine.destroySwapChain(it) }; swap=null }
        override fun onResized(width:Int,height:Int) { w=width.coerceAtLeast(1); h=height.coerceAtLeast(1); view.viewport=Viewport(0,0,w,h); val aspect=w.toDouble()/h; camera.setProjection(Camera.Projection.ORTHO,-aspect,aspect,-1.0,1.0,.1,100.0); cards.forEach(::updateCard) }
        override fun doFrame(frameTimeNanos:Long) { if(dead) return; if(ready&&swap!=null) { try { resourceLoader.asyncUpdateLoad(); if(renderer.beginFrame(swap!!,frameTimeNanos)) { renderer.render(view); renderer.endFrame() } } catch(t:Throwable) { Log.e(TAG,"Filament frame failed",t) } }; Choreographer.getInstance().postFrameCallback(this) }
        fun pause(){ Choreographer.getInstance().removeFrameCallback(this) }
        fun resume(){ if(!dead&&ready) Choreographer.getInstance().postFrameCallback(this) }
        fun destroy(){ if(dead)return; dead=true; Choreographer.getInstance().removeFrameCallback(this); ui.detach(); cards.toList().forEach { removeModel(it) }; resourceLoader.destroy(); assetLoader.destroy(); materials.destroyMaterials(); materials.destroy(); swap?.let { engine.destroySwapChain(it) }; engine.destroyView(view); engine.destroyRenderer(renderer); engine.destroyScene(scene); engine.destroyCameraComponent(cameraEntity); EntityManager.get().destroy(cameraEntity); engine.destroy() }
    }
}
