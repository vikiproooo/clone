package com.clone.app

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CompoundButton
import android.widget.ImageButton
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.clone.app.state.EditorController

class LayersSheet private constructor(
    private val context: Context,
    private val controller: EditorController,
) : Dialog(context, R.style.Theme_Clone_DialogBottomSheet) {

    private var adapter: LayersAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.sheet_layers)

        val recycler = findViewById<RecyclerView>(R.id.layersList)
        recycler.layoutManager = LinearLayoutManager(context)
        adapter = LayersAdapter(context, controller)
        recycler.adapter = adapter

        findViewById<ImageButton>(R.id.addLayer).setOnClickListener {
            controller.addLayer()
            adapter?.notifyDataSetChanged()
        }

        findViewById<TextView>(R.id.closeLayers).setOnClickListener { dismiss() }
    }

    override fun onStart() {
        super.onStart()
        adapter?.notifyDataSetChanged()
    }

    companion object {
        fun show(context: Context, controller: EditorController) {
            LayersSheet(context, controller).show()
        }
    }
}

class LayersAdapter(
    private val context: Context,
    private val controller: EditorController,
) : RecyclerView.Adapter<LayersAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_layer, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(position)
    }

    override fun getItemCount(): Int = controller.getProject().layers.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val nameView: TextView = itemView.findViewById(R.id.layerName)
        private val countView: TextView = itemView.findViewById(R.id.layerCount)
        private val visSwitch: SwitchCompat = itemView.findViewById(R.id.layerVisible)
        private val lockSwitch: SwitchCompat = itemView.findViewById(R.id.layerLocked)
        private val opacityBar: SeekBar = itemView.findViewById(R.id.layerOpacity)
        private val upBtn: ImageButton = itemView.findViewById(R.id.layerUp)
        private val downBtn: ImageButton = itemView.findViewById(R.id.layerDown)
        private val deleteBtn: ImageButton = itemView.findViewById(R.id.layerDelete)
        private var position: Int = 0

        fun bind(position: Int) {
            this.position = position
            val project = controller.getProject()
            val layer = project.layers[position]
            nameView.text = layer.name
            val frame = controller.getCurrentFrame()
            val count = frame?.elementsFor(layer.id)?.size ?: 0
            countView.text = "$count ${if (count == 1) "drawing" else "drawings"}"

            visSwitch.setOnCheckedChangeListener(null)
            visSwitch.isChecked = layer.visible
            lockSwitch.setOnCheckedChangeListener(null)
            lockSwitch.isChecked = layer.locked
            opacityBar.progress = (layer.opacity * 100).toInt()

            visSwitch.setOnCheckedChangeListener { _, checked ->
                controller.setLayerVisible(position, checked)
            }
            lockSwitch.setOnCheckedChangeListener { _, checked ->
                controller.setLayerLocked(position, checked)
            }
            opacityBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        controller.setLayerOpacity(position, progress / 100f)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            })

            upBtn.isEnabled = position > 0
            downBtn.isEnabled = position < project.layers.size - 1
            upBtn.setOnClickListener {
                controller.moveLayer(position, position - 1)
                notifyDataSetChanged()
            }
            downBtn.setOnClickListener {
                controller.moveLayer(position, position + 1)
                notifyDataSetChanged()
            }
            deleteBtn.setOnClickListener {
                if (project.layers.size > 1) {
                    controller.deleteLayer()
                    notifyDataSetChanged()
                }
            }

            itemView.setOnClickListener { controller.selectLayer(position) }
            itemView.setBackgroundColor(
                if (position == controller.getLayerIndex())
                    context.getColor(R.color.layerSelected)
                else
                    context.getColor(android.R.color.transparent),
            )
        }
    }
}
